import { useState, useEffect } from 'react'
import { getMetrics } from '../api/client'

const BUCKET_COLORS = {
  BANK_DECLINE: 'var(--amber)',
  USER_ERROR: 'var(--teal)',
  TECHNICAL_FAILURE: '#6366f1',
  INSUFFICIENT_FUNDS: 'var(--terracotta)',
  FRAUD_RISK: 'var(--bone-dim)'
}

const BUCKET_LABELS = {
  BANK_DECLINE: 'Bank decline',
  USER_ERROR: 'User error',
  TECHNICAL_FAILURE: 'Technical failure',
  INSUFFICIENT_FUNDS: 'Insufficient funds',
  FRAUD_RISK: 'Fraud risk'
}

export default function RecoveryRateChart() {
  const [data, setData] = useState([])

  useEffect(() => {
    getMetrics().then(m => {
      setData(m.recoveryRateByBucket.map(d => ({
        ...d,
        label: BUCKET_LABELS[d.bucket] || d.bucket,
        color: BUCKET_COLORS[d.bucket] || 'var(--bone-dim)'
      })))
    })
  }, [])

  return (
    <div className="panel">
      <h3>Recovery rate by bucket</h3>
      <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
        {data.map(d => (
          <div key={d.bucket} style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
            <span className="mono" style={{ width: '110px', fontSize: '11px', color: 'var(--bone-dim)', flexShrink: 0 }}>
              {d.label}
            </span>
            <div style={{ flex: 1, height: '8px', background: 'var(--ink-3)', borderRadius: '4px', overflow: 'hidden' }}>
              <div style={{ height: '100%', width: `${d.rate}%`, background: d.color, borderRadius: '4px', transition: 'width .6s ease' }}></div>
            </div>
            <span className="mono" style={{ fontSize: '12px', fontWeight: 600, width: '40px', textAlign: 'right', color: d.color }}>
              {d.rate}%
            </span>
          </div>
        ))}
      </div>
    </div>
  )
}
