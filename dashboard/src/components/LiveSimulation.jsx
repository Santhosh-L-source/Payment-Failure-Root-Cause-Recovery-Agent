import { useState, useRef, useCallback } from 'react'
import { simulateEvent, simulateBurst } from '../api/client'

const BUCKET_LABELS = {
  BANK_DECLINE: 'Bank Decline',
  USER_ERROR: 'User Error',
  TECHNICAL_FAILURE: 'Technical Failure',
  INSUFFICIENT_FUNDS: 'Insufficient Funds',
  FRAUD_RISK: 'Fraud Risk'
}

const BUCKET_BADGE = {
  BANK_DECLINE: 'badge-amber',
  USER_ERROR: 'badge-teal',
  TECHNICAL_FAILURE: 'badge-dim',
  INSUFFICIENT_FUNDS: 'badge-terracotta',
  FRAUD_RISK: 'badge-terracotta'
}

const formatINR = (v) => new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 }).format(v)

export default function LiveSimulation() {
  const [running, setRunning] = useState(false)
  const [feed, setFeed] = useState([])
  const [stats, setStats] = useState({ processed: 0, recovered: 0, revenue: 0 })
  const intervalRef = useRef(null)

  const processResult = useCallback((result) => {
    const item = { ...result, id: crypto.randomUUID(), diagnosing: true, timestamp: new Date() }
    setFeed(prev => [item, ...prev].slice(0, 50))

    setTimeout(() => {
      setFeed(prev => prev.map(f => f.id === item.id ? { ...f, diagnosing: false } : f))
      setStats(prev => ({
        processed: prev.processed + 1,
        recovered: result.recovered ? prev.recovered + 1 : prev.recovered,
        revenue: result.recovered ? prev.revenue + result.amount : prev.revenue
      }))
    }, 1200)
  }, [])

  function startSimulation() {
    setRunning(true)
    intervalRef.current = setInterval(async () => {
      try {
        const result = await simulateEvent()
        processResult(result)
      } catch { /* continue */ }
    }, 2500)
  }

  function stopSimulation() {
    setRunning(false)
    if (intervalRef.current) { clearInterval(intervalRef.current); intervalRef.current = null }
  }

  async function handleBurst() {
    try {
      const results = await simulateBurst(5)
      results.forEach((r, i) => setTimeout(() => processResult(r), i * 400))
    } catch { /* continue */ }
  }

  const recoveryRate = stats.processed > 0 ? Math.round(stats.recovered / stats.processed * 100) : 0

  return (
    <div>
      {/* Tape - session counter */}
      <div className="tape">
        <div className="tape-label">
          Live session · agent processing events in real-time
        </div>
        <div className="tape-row">
          <div className="tape-amount">
            <span className="cur">₹</span>{formatINR(stats.revenue).replace('₹', '') || '0'}
          </div>
          <div className="tape-meta">
            {stats.recovered} of {stats.processed} recovered · {recoveryRate}% session rate
          </div>
        </div>
        <svg className="ekg" viewBox="0 0 800 56" preserveAspectRatio="none">
          <path d="M0,28 L120,28 L136,10 L150,46 L164,28 L280,28 L296,28 L310,6 L322,50 L336,28 L460,28 L476,28 L490,14 L502,42 L516,28 L640,28 L656,28 L670,8 L684,48 L698,28 L800,28"/>
        </svg>
      </div>

      {/* Controls */}
      <div className="kpi-strip" style={{ gridTemplateColumns: 'auto auto 1fr 1fr 1fr' }}>
        <div className="kpi-card" style={{ display: 'flex', alignItems: 'center', padding: '12px 18px' }}>
          {!running ? (
            <button className="btn btn-primary" onClick={startSimulation}>&#9654; Start</button>
          ) : (
            <button className="btn btn-danger" onClick={stopSimulation}>&#9632; Stop</button>
          )}
        </div>
        <div className="kpi-card" style={{ display: 'flex', alignItems: 'center', padding: '12px 18px' }}>
          <button className="btn btn-ghost" onClick={handleBurst}>&#9889; Burst 5&times;</button>
        </div>
        <div className="kpi-card">
          <div className="kpi-label">Processed</div>
          <div className="kpi-value">{stats.processed}</div>
        </div>
        <div className="kpi-card">
          <div className="kpi-label">Recovered</div>
          <div className="kpi-value" style={{ color: 'var(--teal)' }}>{stats.recovered}</div>
        </div>
        <div className="kpi-card">
          <div className="kpi-label">Revenue saved</div>
          <div className="kpi-value" style={{ color: 'var(--amber)' }}>{formatINR(stats.revenue)}</div>
        </div>
      </div>

      {/* Event feed */}
      <div className="sim-feed">
        {feed.length === 0 && (
          <div className="panel" style={{ textAlign: 'center', padding: '48px' }}>
            <div className="mono" style={{ color: 'var(--bone-dim)', fontSize: '12px' }}>
              Click "Start" or "Burst" to watch the agent diagnose and act on payment failures
            </div>
          </div>
        )}

        {feed.map(item => (
          <div key={item.id} className={`sim-card animate-in ${!item.diagnosing ? 'classified' : ''}`}>
            <div className="sim-card-head">
              <div className="meta">
                <span>{item.timestamp.toLocaleTimeString()}</span>
                <span className="amount">{formatINR(item.amount)}</span>
                <span className={`badge ${BUCKET_BADGE[item.predictedBucket] || 'badge-dim'}`} style={{ marginLeft: '8px', opacity: item.diagnosing ? 0 : 1, transition: 'opacity .3s' }}>
                  {item.paymentMethod?.toUpperCase()}
                </span>
              </div>
              {item.diagnosing ? (
                <div className="diagnosing-indicator">
                  <span className="spin"></span>
                  Diagnosing&hellip;
                </div>
              ) : (
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                  <span className={`badge ${BUCKET_BADGE[item.predictedBucket] || 'badge-dim'}`}>
                    {BUCKET_LABELS[item.predictedBucket]}
                  </span>
                  <span className={`conf ${item.confidenceScore > 0.8 ? 'conf-high' : item.confidenceScore > 0.6 ? 'conf-mid' : 'conf-low'}`}>
                    {(item.confidenceScore * 100).toFixed(0)}%
                  </span>
                </div>
              )}
            </div>

            {!item.diagnosing && (
              <div className="sim-card-foot">
                <span className="sim-reasoning">&ldquo;{item.reasoningText}&rdquo;</span>
                <span style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                  {item.recovered && <span className="badge badge-teal">recovered</span>}
                  <span className="mono" style={{ fontSize: '10px', color: 'var(--bone-dim)' }}>
                    {item.actionTaken?.replace(/_/g, ' ').toLowerCase()}
                  </span>
                </span>
              </div>
            )}
          </div>
        ))}
      </div>
    </div>
  )
}
