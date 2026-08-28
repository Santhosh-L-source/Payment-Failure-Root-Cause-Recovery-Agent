import { useState, useEffect } from 'react'
import { getExceptions, getMetrics } from '../api/client'

function confClass(score) {
  if (score >= 0.8) return 'conf conf-high'
  if (score >= 0.6) return 'conf conf-mid'
  return 'conf conf-low'
}

const formatINR = (v) => new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 }).format(v)

export default function ExceptionList() {
  const [exceptions, setExceptions] = useState([])
  const [metrics, setMetrics] = useState(null)

  useEffect(() => {
    getExceptions().then(setExceptions)
    getMetrics().then(setMetrics)
  }, [])

  const totalAtRisk = exceptions.reduce((s, e) => s + (e.amount || 0), 0)
  const avgConfidence = exceptions.length > 0
    ? (exceptions.reduce((s, e) => s + (e.confidenceScore || 0), 0) / exceptions.length)
    : 0
  const fraudCount = exceptions.filter(e => e.predictedBucket === 'FRAUD_RISK').length
  const ambiguousCount = exceptions.length - fraudCount

  if (exceptions.length === 0) {
    return (
      <div>
        <div className="tape" style={{ borderColor: 'var(--teal)', background: 'rgba(63,167,150,.04)' }}>
          <div className="tape-label">Exception queue &middot; confidence threshold 0.6</div>
          <div className="tape-row">
            <div className="tape-amount" style={{ fontSize: '32px' }}>0 events</div>
            <div className="tape-meta">Queue is clear &mdash; all classifications above confidence threshold</div>
          </div>
        </div>
      </div>
    )
  }

  return (
    <div>
      {/* Tape - exception summary */}
      <div className="tape" style={{ borderColor: 'rgba(193,80,46,.3)' }}>
        <div className="tape-label">
          Exception queue &middot; {exceptions.length} event{exceptions.length !== 1 ? 's' : ''} below confidence threshold (0.6)
        </div>
        <div className="tape-row">
          <div className="tape-amount" style={{ color: 'var(--terracotta)', fontSize: '32px' }}>
            <span className="cur">&rupee;</span>{formatINR(totalAtRisk).replace('₹', '')}
          </div>
          <div className="tape-meta">revenue at risk &middot; requires manual review</div>
        </div>
      </div>

      {/* KPI strip */}
      <div className="kpi-strip" style={{ gridTemplateColumns: 'repeat(4, 1fr)', marginBottom: '20px' }}>
        <div className="kpi-card">
          <div className="kpi-label">Queue depth</div>
          <div className="kpi-value" style={{ color: 'var(--terracotta)' }}>{exceptions.length}</div>
          <div className="kpi-sub">Events pending review</div>
        </div>
        <div className="kpi-card">
          <div className="kpi-label">Avg confidence</div>
          <div className="kpi-value" style={{ color: 'var(--amber)' }}>{(avgConfidence * 100).toFixed(0)}%</div>
          <div className="kpi-sub">Below 60% threshold</div>
        </div>
        <div className="kpi-card">
          <div className="kpi-label">Ambiguous</div>
          <div className="kpi-value">{ambiguousCount}</div>
          <div className="kpi-sub">Conflicting signals</div>
        </div>
        <div className="kpi-card">
          <div className="kpi-label">Fraud flagged</div>
          <div className="kpi-value" style={{ color: 'var(--terracotta)' }}>{fraudCount}</div>
          <div className="kpi-sub">High risk score</div>
        </div>
      </div>

      {/* Cost callout */}
      {metrics && (
        <div className="ledger" style={{ marginBottom: '20px' }}>
          <div className="ledger-row risk">
            <div className="label">False-positive cost</div>
            <div className="amt">{formatINR(totalAtRisk * 0.02)}</div>
            <div><div className="bar-track"><div className="bar-fill" style={{ width: `${Math.min(exceptions.length / (metrics.totalFailures || 75) * 100, 100)}%` }}></div></div></div>
            <div className="pct">{exceptions.length} of {metrics.totalFailures} events ({Math.round(exceptions.length / (metrics.totalFailures || 75) * 100)}%)</div>
          </div>
          <div className="ledger-row pending">
            <div className="label">Estimated review time</div>
            <div className="amt">{exceptions.length * 2}m</div>
            <div><div className="bar-track"><div className="bar-fill" style={{ width: '60%' }}></div></div></div>
            <div className="pct">~2 min per event manual triage</div>
          </div>
        </div>
      )}

      {/* Exception table */}
      <div style={{ border: '1px solid var(--line)', borderRadius: '10px', overflow: 'hidden' }}>
        <div className="exception-banner">
          <span className="exception-dot"></span>
          {exceptions.length} event{exceptions.length !== 1 ? 's' : ''} require manual classification
        </div>
        <table className="data-table" style={{ border: 'none', borderRadius: 0 }}>
          <thead>
            <tr>
              <th>Event ID</th>
              <th>Amount</th>
              <th>Error code</th>
              <th>Predicted bucket</th>
              <th>Confidence</th>
              <th>Reasoning</th>
            </tr>
          </thead>
          <tbody>
            {exceptions.map(event => (
              <tr key={event.eventId}>
                <td className="mono" style={{ fontSize: '11px' }}>{event.eventId.slice(0, 10)}&hellip;</td>
                <td style={{ fontWeight: 500 }}>&rupee;{event.amount?.toLocaleString()}</td>
                <td className="mono" style={{ fontSize: '11px', color: 'var(--bone-dim)' }}>{event.errorCode}</td>
                <td><span className="badge badge-amber">{event.predictedBucket?.replace(/_/g, ' ')}</span></td>
                <td><span className={confClass(event.confidenceScore)}>{event.confidenceScore?.toFixed(2)}</span></td>
                <td style={{ maxWidth: '240px', overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap', fontSize: '11px', color: 'var(--bone-dim)' }}>
                  {event.reasoningText}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}
