# Payment Failure Root-Cause & Recovery Agent

An intelligent agent that closes the full payment recovery loop: detect failure → diagnose root cause → choose recovery action → execute → measure recovered revenue.

Built for the Razorpay AI Buildathon 2026, Track 3: AI Revenue Recovery.

## Architecture

```
Payment Event ──→ Ingestion (idempotent) ──→ Async Classification ──→ State Machine ──→ Recovery Action
                       │                            │                       │                  │
                  Dedup check              Circuit Breaker            Confidence Gate    WhatsApp API
                  (merchant+txnRef)        (Groq LLM fallback)       (< 0.6 → review)  (rate-limited)
                                                   │
                                            Retry w/ backoff
                                            (3x, exp 1s/2s/4s)
```

## Root-Cause Buckets

| Bucket | Signal Pattern | Recovery Action | Recovery Rate |
|--------|---------------|-----------------|---------------|
| BANK_DECLINE | Issuer decline code, no user error | WhatsApp: suggest alternate method | 37% |
| USER_ERROR | Wrong OTP/CVV, session timeout | WhatsApp: "almost there" nudge + fresh link | 50% |
| TECHNICAL_FAILURE | Gateway timeout, network drop | Silent auto-retry after delay | 38% |
| INSUFFICIENT_FUNDS | Low balance decline code | Scheduled payday reminder (day 25-30) | 25% |
| FRAUD_RISK | High risk score, velocity flags | No action - manual review only | 0% |

## Tech Stack

- **Backend:** Spring Boot 3.2 + Java 17 + MySQL (H2 for dev)
- **Classification:** Groq API (Llama 3.3 70B) with structured JSON output, rule-based fallback
- **Resilience:** Resilience4j (circuit breaker, rate limiter), Spring Retry (exponential backoff)
- **Messaging:** Meta WhatsApp Business Cloud API (rate-limited to 5/sec burst)
- **Dashboard:** React + Vite + Recharts (custom ledger/pulse design system)

## Quick Start

### Backend (Spring Boot)

```bash
cd payment-recovery-agent

# Copy environment variables
cp .env.example .env
# Edit .env with your GROQ_API_KEY (optional — rule-based classifier works without it)

# Run with dev profile (H2 in-memory database, 75 pre-seeded events)
mvn spring-boot:run
```

The backend starts at http://localhost:8080 with 75 pre-seeded synthetic events.

### Dashboard (React)

```bash
cd dashboard
npm install
npm run dev
```

Dashboard runs at http://localhost:3000, proxying API calls to :8080.

## API Endpoints

| Method | Path | Description |
|--------|------|-------------|
| POST | /api/events | Ingest a payment failure event (idempotent, 202 Accepted) |
| GET | /api/events | List all events with classification |
| GET | /api/events/{id} | Event detail with action log + outcome |
| GET | /api/events/exceptions | Events in manual review (low confidence / fraud) |
| POST | /api/events/{id}/classify | Trigger classification for one event |
| POST | /api/events/classify-all | Batch classify all FAILED events |
| POST | /api/events/{id}/retry-outcome | Record retry outcome |
| GET | /api/metrics | Recovery metrics dashboard data |
| POST | /api/simulate/event | Simulate a random payment failure |
| POST | /api/simulate/burst?count=N | Simulate N events in burst |
| POST | /api/agent/chat | AI agent chat (natural language queries) |

### Admin Endpoints

| Method | Path | Description |
|--------|------|-------------|
| GET | /api/admin/circuit-breaker/state | Current CB state + metrics |
| POST | /api/admin/circuit-breaker/force-open | Force circuit breaker OPEN (demo) |
| POST | /api/admin/circuit-breaker/reset | Reset to CLOSED |
| POST | /api/admin/reset-demo | Wipe DB and re-seed 75 fresh events |

## Production Hardening

| Feature | Implementation | Why |
|---------|---------------|-----|
| Async classification | `@Async` with dedicated `ThreadPoolTaskExecutor` (4-8 threads) | POST returns 202 immediately; classification doesn't block ingestion |
| Retry with backoff | `@Retryable` maxAttempts=3, exponential 1s→2s→4s | Only retries transient errors (429, 5xx, timeouts) — not 4xx |
| Idempotent ingestion | Unique constraint `(merchant_id, transaction_ref)` | Duplicate webhook = same response, no double-processing |
| Circuit breaker | Resilience4j sliding window (20 calls, 50% failure threshold) | After N failures, fast-fail to MANUAL_REVIEW — no cascading timeouts |
| Rate limiting | Resilience4j `RateLimiter` on WhatsApp sends (5/sec) | Prevent burst abuse of messaging API |
| DB indexing | Indexes on `recovery_state`, `merchant_id`, `event_id` | Query performance at scale |
| Config externalization | `@ConfigurationProperties` for all tunable values | Change thresholds without recompile |
| Structured logging | MDC correlation ID (`eventId`) on every log line | Trace a single event through the entire pipeline |

## Key Design Decisions

1. **Confidence gating:** Classification confidence < 0.6 routes to manual review instead of auto-acting. This is the "bounded and gated" control point.

2. **Fraud guardrail:** FRAUD_RISK is never inferred from ambiguity. Only explicit high risk_score (>0.7) or velocity data triggers it. Prevents false-flag over-escalation.

3. **Nudge cap:** Max 3 WhatsApp messages per event with escalating urgency. Hard stop on retry_success = true.

4. **Circuit breaker wraps all classification** — not just LLM calls. Even rule-based fallback runs inside the breaker. If classification itself is broken (DB issue, thread exhaustion), events degrade gracefully to manual review rather than hanging.

5. **Intentionally messy data:** The 75-event seed includes 20 ambiguous events with conflicting signals (e.g., poor network + OTP error, high risk score + clear user error) to demonstrate honest classification behavior.

6. **False-positive metric is a proxy:** The dashboard's "false-positive cost" counts nudges without a recorded outcome — i.e., cases where we sent a WhatsApp message but can't confirm recovery. This approximates wasted messaging cost, but it's not a true false-positive rate (which would require a no-nudge control group). We're transparent about this limitation.

## The "What Broke" Story

### 1. Classifier confusion (design phase)
The classifier initially confused TECHNICAL_FAILURE with USER_ERROR because both had short session durations. Adding `network_signal` as a distinguishing feature resolved the ambiguity: TECHNICAL_FAILURE correlates with POOR/DROPPED network signal, while USER_ERROR shows GOOD network with high otp_attempts.

### 2. Circuit breaker only proved the happy path (hardening phase)
After implementing the circuit breaker, initial testing only verified the CLOSED state — events classified normally. But that's the easy part. The breaker never actually tripped during tests because all classification succeeded.

**What we fixed:** Restructured `classify()` so the circuit breaker wraps ALL classification (rules + LLM), not just the LLM path. Added admin endpoints to force-open the breaker for demo. The verification script now proves the full lifecycle: CLOSED (normal) → OPEN (fast-fail to MANUAL_REVIEW) → RESET (normal resumes).

### 3. Load test diluted metrics
Running 100 concurrent events for the throughput test polluted the demo database. All load-test events had GATEWAY_ERROR and went to MANUAL_REVIEW when the breaker tripped mid-test, dragging recovery rate from 37% to 15%.

**What we fixed:** Added `/api/admin/reset-demo` to wipe and re-seed cleanly. The demo starts fresh every time.

## Metrics (on seeded data)

| Metric | Value |
|--------|-------|
| Total events | 75 |
| Overall recovery rate | 37.3% |
| Revenue recovered | ~4.85L |
| Revenue pending | ~5.12L |
| Revenue at risk (manual review) | ~2.70L |
| Exception queue | 18 events |
| Load test throughput | ~7 events/sec (local, single-instance) |

## Known Limitations

- **In-memory async queue:** PENDING_CLASSIFICATION events are lost on crash. Production would use a persistent message queue (SQS/Kafka).
- **Load test numbers are local/single-instance** — not production throughput claims.
- **Circuit breaker tested via admin force-open** — production would trip from real Groq API 5xx errors after threshold.
- **WhatsApp integration is simulated** — logs the action, doesn't hit a real messaging API without valid credentials.
- **H2 dev database** — MySQL profile exists but not tested under load.

## Running the Verification Script

```bash
# Backend must be running on localhost:8080
bash scripts/verify-resilience.sh
```

Tests: idempotent ingestion, async classification, rate limiting, health endpoint security, load test (100 concurrent), circuit breaker CLOSED/OPEN/RESET lifecycle.

## Project Structure

```
payment-recovery-agent/
├── src/main/java/com/razorpay/recovery/
│   ├── config/          # AsyncConfig, ResilienceConfig, RetryConfig, RecoveryProperties
│   ├── controller/      # PaymentEventController, AdminController, SimulationController
│   ├── entity/          # PaymentFailureEvent, RecoveryActionLog, OutcomeTracking
│   ├── service/         # ClassificationService, RecoveryStateMachine, WhatsAppService, MetricsService
│   ├── exception/       # TransientApiException (retry discrimination)
│   └── seeder/          # DataSeeder (75 synthetic events with outcomes)
├── dashboard/           # React frontend (Vite + Recharts)
├── scripts/             # verify-resilience.sh
└── .env.example         # Required environment variables
```
