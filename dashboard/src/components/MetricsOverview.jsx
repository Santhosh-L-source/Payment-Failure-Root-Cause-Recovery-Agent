import { useState, useEffect } from 'react'
import { getMetrics } from '../api/client'

export default function MetricsOverview() {
  const [metrics, setMetrics] = useState(null)

  useEffect(() => { getMetrics().then(setMetrics) }, [])

  if (!metrics) return null

  const cards = [
    { label: 'Total failures', value: metrics.totalFailures.toLocaleString(), sub: 'Events processed' },
    { label: 'Recovery rate', value: `${(metrics.overallRecoveryRate * 100).toFixed(1)}%`, sub: 'Successfully recovered' },
    { label: 'Avg recovery time', value: `${metrics.avgTimeToRecovery}m`, sub: 'Minutes to recovery' },
    { label: 'Pending review', value: metrics.pendingManualReview, sub: 'Awaiting manual review' }
  ]

  return (
    <div className="kpi-strip">
      {cards.map(card => (
        <div className="kpi-card" key={card.label}>
          <div className="kpi-label">{card.label}</div>
          <div className="kpi-value">{card.value}</div>
          <div className="kpi-sub">{card.sub}</div>
        </div>
      ))}
    </div>
  )
}
