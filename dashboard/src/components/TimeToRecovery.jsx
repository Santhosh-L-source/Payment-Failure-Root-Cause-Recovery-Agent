import { useState, useEffect } from 'react'
import { getMetrics } from '../api/client'

const BUCKET_LABELS = {
  BANK_DECLINE: 'Bank decline',
  USER_ERROR: 'User error',
  TECHNICAL_FAILURE: 'Technical failure',
  INSUFFICIENT_FUNDS: 'Low balance',
  FRAUD_RISK: 'Fraud risk'
}

function formatTime(minutes) {
  if (minutes === null || minutes === 0) return 'N/A'
  if (minutes < 60) return `${minutes.toFixed(1)}m`
  if (minutes < 1440) return `${(minutes / 60).toFixed(1)}h`
  return `${(minutes / 1440).toFixed(1)}d`
}

export default function TimeToRecovery() {
  const [data, setData] = useState([])

  useEffect(() => {
    getMetrics().then(m => {
      setData(
        m.timeToRecoveryByBucket
          .filter(d => d.avgMinutes !== null && d.avgMinutes > 0)
          .map(d => ({
            ...d,
            label: BUCKET_LABELS[d.bucket] || d.bucket
          }))
      )
    })
  }, [])

  const maxMinutes = Math.max(...data.map(d => d.avgMinutes || 0), 1)

  return (
    <div className="panel">
      <h3>Avg time to recovery</h3>
      {data.length === 0 ? (
        <div className="mono" style={{ fontSize: '12px', color: 'var(--bone-dim)' }}>
          No recovery data yet
        </div>
      ) : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
          {data.map(d => (
            <div key={d.bucket} style={{ display: 'flex', alignItems: 'center', gap: '12px' }}>
              <span className="mono" style={{ width: '110px', fontSize: '11px', color: 'var(--bone-dim)', flexShrink: 0 }}>
                {d.label}
              </span>
              <div style={{ flex: 1, height: '8px', background: 'var(--ink-3)', borderRadius: '4px', overflow: 'hidden' }}>
                <div style={{
                  height: '100%',
                  width: `${Math.min(d.avgMinutes / maxMinutes * 100, 100)}%`,
                  background: 'var(--amber)',
                  borderRadius: '4px',
                  transition: 'width .6s ease'
                }}></div>
              </div>
              <span className="mono" style={{ fontSize: '12px', fontWeight: 500, width: '50px', textAlign: 'right', color: 'var(--bone)' }}>
                {formatTime(d.avgMinutes)}
              </span>
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
