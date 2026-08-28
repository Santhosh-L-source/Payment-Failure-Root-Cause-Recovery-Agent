import { useState, useEffect } from 'react'
import { getMetrics } from '../api/client'

const formatINR = (value) =>
  new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 }).format(value)

export default function RevenueImpact() {
  const [metrics, setMetrics] = useState(null)

  useEffect(() => { getMetrics().then(setMetrics) }, [])

  if (!metrics) return null

  const recovered = metrics.revenueRecovered || 0
  const pending = metrics.revenuePending || 0
  const atRisk = metrics.revenueAtRisk || 0
  const total = recovered + pending + atRisk
  const recoveredPct = total > 0 ? Math.round(recovered / total * 100) : 0
  const pendingPct = total > 0 ? Math.round(pending / total * 100) : 0
  const atRiskPct = total > 0 ? Math.round(atRisk / total * 100) : 0

  const topActions = (metrics.topRecoveryActions || []).filter(a => a.action !== 'MANUAL_REVIEW_NO_ACTION')

  return (
    <>
      {/* Tape - hero recovery counter */}
      <div className="tape">
        <div className="tape-label">
          Total revenue recovered · from {metrics.totalFailures} failed payment events
        </div>
        <div className="tape-row">
          <div className="tape-amount"><span className="cur">₹</span>{formatINR(recovered).replace('₹', '')}</div>
          <div className="tape-meta">{recoveredPct}% of total failed value · updated live</div>
        </div>
        <svg className="ekg" viewBox="0 0 800 56" preserveAspectRatio="none">
          <path d="M0,28 L120,28 L136,10 L150,46 L164,28 L280,28 L296,28 L310,6 L322,50 L336,28 L460,28 L476,28 L490,14 L502,42 L516,28 L640,28 L656,28 L670,8 L684,48 L698,28 L800,28"/>
        </svg>
      </div>

      {/* Ledger rows */}
      <div className="ledger">
        <div className="ledger-row recovered">
          <div className="label">Revenue recovered</div>
          <div className="amt">{formatINR(recovered)}</div>
          <div><div className="bar-track"><div className="bar-fill" style={{ width: `${recoveredPct}%` }}></div></div></div>
          <div className="pct">{recoveredPct}% of total value</div>
        </div>
        <div className="ledger-row pending">
          <div className="label">Revenue pending</div>
          <div className="amt">{formatINR(pending)}</div>
          <div><div className="bar-track"><div className="bar-fill" style={{ width: `${pendingPct}%` }}></div></div></div>
          <div className="pct">{pendingPct}% awaiting retry</div>
        </div>
        <div className="ledger-row risk">
          <div className="label">Revenue at risk</div>
          <div className="amt">{formatINR(atRisk)}</div>
          <div><div className="bar-track"><div className="bar-fill" style={{ width: `${atRiskPct}%` }}></div></div></div>
          <div className="pct">{atRiskPct}% manual review</div>
        </div>
      </div>

      {/* Two-panel: distribution + actions */}
      <div className="grid2">
        <div className="panel">
          <h3>Revenue distribution</h3>
          <div className="stack-bar">
            <div style={{ width: `${recoveredPct}%`, background: 'var(--teal)' }}></div>
            <div style={{ width: `${pendingPct}%`, background: 'var(--amber)' }}></div>
            <div style={{ width: `${atRiskPct}%`, background: 'var(--terracotta)' }}></div>
          </div>
          <div className="legend">
            <div className="legend-item">
              <span className="sw"><span className="swatch" style={{ background: 'var(--teal)' }}></span>Recovered</span>
              <span>{recoveredPct}%</span>
            </div>
            <div className="legend-item">
              <span className="sw"><span className="swatch" style={{ background: 'var(--amber)' }}></span>Pending</span>
              <span>{pendingPct}%</span>
            </div>
            <div className="legend-item">
              <span className="sw"><span className="swatch" style={{ background: 'var(--terracotta)' }}></span>At risk</span>
              <span>{atRiskPct}%</span>
            </div>
          </div>
        </div>

        <div className="panel">
          <h3>Top performing actions</h3>
          {topActions.map(action => (
            <div className="action-row" key={action.action}>
              <div>
                <div className="name">{action.action.replace(/_/g, ' ').toLowerCase()}</div>
                <div className="n">{action.count} events processed</div>
              </div>
              <div className="pct">{Math.round(action.successRate * 100)}%</div>
            </div>
          ))}
        </div>
      </div>
    </>
  )
}
