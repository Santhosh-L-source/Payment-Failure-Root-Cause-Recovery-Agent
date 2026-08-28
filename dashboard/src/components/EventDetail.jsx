function confClass(score) {
  if (score >= 0.8) return 'conf conf-high'
  if (score >= 0.6) return 'conf conf-mid'
  return 'conf conf-low'
}

export default function EventDetail({ event, onBack }) {
  if (!event) return null

  const timelineSteps = [
    { label: 'Payment failed', time: event.failureTimestamp, status: 'done' },
    { label: 'Classified', time: event.failureTimestamp, status: 'done' },
    { label: `Action: ${event.actionTaken?.replace(/_/g, ' ').toLowerCase() || 'none'}`, time: event.failureTimestamp, status: event.actionTaken ? 'done' : 'skipped' },
    { label: event.retrySuccess ? 'Recovered' : 'Pending', time: event.retryTimestamp, status: event.retrySuccess ? 'done' : 'pending' }
  ]

  return (
    <div>
      <button className="back-link" onClick={onBack}>← Back to events</button>

      <div className="detail-grid">
        <div>
          {/* Event fields */}
          <div className="panel" style={{ marginBottom: '20px' }}>
            <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', marginBottom: '16px' }}>
              <h3>Event details</h3>
              <span className="badge badge-amber">{event.predictedBucket?.replace(/_/g, ' ')}</span>
            </div>
            <div className="field-list">
              <FieldRow label="Event ID" value={event.eventId} />
              <FieldRow label="Merchant" value={event.merchantId} />
              <FieldRow label="Customer" value={event.customerId} />
              <FieldRow label="Amount" value={`₹${event.amount?.toLocaleString()}`} />
              <FieldRow label="Payment method" value={event.paymentMethod} />
              <FieldRow label="Error code" value={event.errorCode} />
              <FieldRow label="Time of day" value={event.timeOfDay} />
              <FieldRow label="Device" value={event.deviceType} />
              <FieldRow label="Network" value={event.networkSignal} />
              <FieldRow label="OTP attempts" value={event.otpAttempts ?? 'N/A'} />
              <FieldRow label="Retry count" value={event.retryCount} />
              <FieldRow label="Risk score" value={event.riskScore?.toFixed(2)} />
            </div>
          </div>

          {/* Reasoning */}
          <div className="panel">
            <h3>Classification reasoning</h3>
            <div className="reasoning-block" style={{ marginTop: '12px' }}>
              "{event.reasoningText}"
            </div>
            <div style={{ marginTop: '12px', display: 'flex', alignItems: 'center', gap: '12px' }}>
              <span className="mono" style={{ fontSize: '11px', color: 'var(--bone-dim)' }}>Confidence:</span>
              <div style={{ flex: 1, height: '4px', background: 'var(--ink-3)', borderRadius: '2px', overflow: 'hidden' }}>
                <div style={{
                  height: '100%', borderRadius: '2px',
                  width: `${(event.confidenceScore || 0) * 100}%`,
                  background: event.confidenceScore >= 0.8 ? 'var(--teal)' : event.confidenceScore >= 0.6 ? 'var(--amber)' : 'var(--terracotta)'
                }}></div>
              </div>
              <span className={confClass(event.confidenceScore)}>
                {((event.confidenceScore || 0) * 100).toFixed(0)}%
              </span>
            </div>
          </div>
        </div>

        <div>
          {/* Timeline */}
          <div className="panel" style={{ marginBottom: '20px' }}>
            <h3>Action timeline</h3>
            <div className="timeline" style={{ marginTop: '16px' }}>
              {timelineSteps.map((step, i) => (
                <div className="timeline-step" key={i}>
                  <div className="timeline-track">
                    <div className={`timeline-dot ${step.status === 'done' ? 'done' : step.status === 'pending' ? 'pending' : ''}`}></div>
                    {i < timelineSteps.length - 1 && <div className="timeline-line"></div>}
                  </div>
                  <div className="timeline-text">
                    <div className="tl">{step.label}</div>
                    {step.time && <div className="tt">{new Date(step.time).toLocaleTimeString()}</div>}
                  </div>
                </div>
              ))}
            </div>
          </div>

          {/* Outcome */}
          <div className="panel">
            <h3>Outcome</h3>
            <div style={{
              marginTop: '12px', padding: '14px', borderRadius: '8px',
              border: `1px solid ${event.retrySuccess ? 'var(--teal)' : 'var(--line)'}`,
              background: event.retrySuccess ? 'rgba(63,167,150,.05)' : 'var(--ink-3)'
            }}>
              <div className="mono" style={{
                fontSize: '13px', fontWeight: 500,
                color: event.retrySuccess ? 'var(--teal)' : 'var(--bone-dim)'
              }}>
                {event.retrySuccess ? 'Payment recovered' : event.status === 'MANUAL_REVIEW' ? 'In manual review' : 'Awaiting retry'}
              </div>
              {event.retryTimestamp && (
                <div className="mono" style={{ fontSize: '10px', color: 'var(--bone-dim)', marginTop: '4px' }}>
                  Recovered at {new Date(event.retryTimestamp).toLocaleString()}
                </div>
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  )
}

function FieldRow({ label, value }) {
  return (
    <div className="field-row">
      <span className="fl">{label}</span>
      <span className="fv">{value || '-'}</span>
    </div>
  )
}
