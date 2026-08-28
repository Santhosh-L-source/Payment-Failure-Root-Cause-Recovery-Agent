# Payment Recovery Agent - Dashboard

React metrics dashboard for the Payment Failure Root-Cause & Recovery Agent.

## Setup

```bash
cd payment-recovery-agent/dashboard
npm install
npm run dev
```

Dashboard runs on http://localhost:3000.

## Development

By default, the dashboard uses mock data (no backend required). To connect to the Spring Boot backend:

```bash
VITE_API_URL=http://localhost:8080/api npm run dev
```

The Vite dev server proxies `/api` requests to `localhost:8080` automatically.

## Build

```bash
npm run build
npm run preview
```

## API Endpoints

| Endpoint | Description |
|----------|-------------|
| `GET /api/metrics` | Aggregate metrics (recovery rates, time-to-recovery, counts) |
| `GET /api/events?page=0&size=20` | Paginated event list |
| `GET /api/events/:id` | Single event detail |
| `GET /api/events/exceptions` | Events with confidence < 0.6 |

## Tech Stack

- React 18 + Vite
- TailwindCSS
- Recharts (charts)
- Axios (HTTP client)
