import { useState, useEffect } from 'react'
import { getEvents } from '../api/client'

const BUCKET_BADGE = {
  BANK_DECLINE: 'badge-amber',
  USER_ERROR: 'badge-teal',
  TECHNICAL_FAILURE: 'badge-dim',
  INSUFFICIENT_FUNDS: 'badge-terracotta',
  FRAUD_RISK: 'badge-terracotta'
}

const STATUS_BADGE = {
  RECOVERED: 'badge-teal',
  ACTION_TAKEN: 'badge-amber',
  PENDING: 'badge-dim',
  MANUAL_REVIEW: 'badge-terracotta',
  MAX_ATTEMPTS: 'badge-terracotta',
  FAILED: 'badge-dim'
}

function confClass(score) {
  if (score >= 0.8) return 'conf conf-high'
  if (score >= 0.6) return 'conf conf-mid'
  return 'conf conf-low'
}

const formatINR = (v) => new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 }).format(v)

export default function EventsTable({ onSelectEvent }) {
  const [events, setEvents] = useState([])
  const [sortField, setSortField] = useState('failureTimestamp')
  const [sortDir, setSortDir] = useState('desc')
  const [filter, setFilter] = useState('ALL')

  useEffect(() => { getEvents(0, 75).then(res => setEvents(res.content)) }, [])

  function handleSort(field) {
    if (sortField === field) {
      setSortDir(d => d === 'asc' ? 'desc' : 'asc')
    } else {
      setSortField(field)
      setSortDir('desc')
    }
  }

  const filtered = filter === 'ALL' ? events : events.filter(e => e.status === filter)

  const sorted = [...filtered].sort((a, b) => {
    const av = a[sortField], bv = b[sortField]
    if (av == null) return 1
    if (bv == null) return -1
    const cmp = av < bv ? -1 : av > bv ? 1 : 0
    return sortDir === 'asc' ? cmp : -cmp
  })

  const statusCounts = events.reduce((acc, e) => {
    acc[e.status] = (acc[e.status] || 0) + 1
    return acc
  }, {})

  const totalRecovered = statusCounts.RECOVERED || 0
  const totalValue = events.reduce((s, e) => s + (e.amount || 0), 0)
  const recoveredValue = events.filter(e => e.status === 'RECOVERED').reduce((s, e) => s + (e.amount || 0), 0)

  const columns = [
    { key: 'eventId', label: 'Event' },
    { key: 'amount', label: 'Amount' },
    { key: 'paymentMethod', label: 'Method' },
    { key: 'errorCode', label: 'Error' },
    { key: 'predictedBucket', label: 'Bucket' },
    { key: 'confidenceScore', label: 'Conf' },
    { key: 'status', label: 'Status' }
  ]

  const FILTERS = [
    { key: 'ALL', label: 'All' },
    { key: 'RECOVERED', label: 'Recovered' },
    { key: 'ACTION_TAKEN', label: 'Action taken' },
    { key: 'PENDING', label: 'Pending' },
    { key: 'MANUAL_REVIEW', label: 'Review' }
  ]

  return (
    <div>
      {/* Ledger summary */}
      <div className="ledger" style={{ marginBottom: '20px' }}>
        <div className="ledger-row recovered">
          <div className="label">Events recovered</div>
          <div className="amt">{totalRecovered} / {events.length}</div>
          <div><div className="bar-track"><div className="bar-fill" style={{ width: `${events.length > 0 ? Math.round(totalRecovered / events.length * 100) : 0}%` }}></div></div></div>
          <div className="pct">{formatINR(recoveredValue)} of {formatINR(totalValue)}</div>
        </div>
      </div>

      {/* Filter strip */}
      <div className="filter-strip">
        {FILTERS.map(f => (
          <button
            key={f.key}
            className={`filter-btn ${filter === f.key ? 'active' : ''}`}
            onClick={() => setFilter(f.key)}
          >
            {f.label}
            {statusCounts[f.key] !== undefined && <span className="filter-count">{statusCounts[f.key]}</span>}
            {f.key === 'ALL' && <span className="filter-count">{events.length}</span>}
          </button>
        ))}
      </div>

      {/* Table */}
      <table className="data-table">
        <thead>
          <tr>
            {columns.map(col => (
              <th key={col.key} onClick={() => handleSort(col.key)}>
                {col.label}
                {sortField === col.key && (sortDir === 'asc' ? ' ↑' : ' ↓')}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {sorted.map(event => (
            <tr key={event.eventId} onClick={() => onSelectEvent(event)}>
              <td className="mono" style={{ fontSize: '11px' }}>{event.eventId.slice(0, 10)}&hellip;</td>
              <td style={{ fontWeight: 500 }}>&rupee;{event.amount.toLocaleString()}</td>
              <td className="mono" style={{ fontSize: '11px', textTransform: 'uppercase' }}>{event.paymentMethod}</td>
              <td className="mono" style={{ fontSize: '11px', color: 'var(--bone-dim)' }}>{event.errorCode}</td>
              <td>
                <span className={`badge ${BUCKET_BADGE[event.predictedBucket] || 'badge-dim'}`}>
                  {event.predictedBucket?.replace(/_/g, ' ')}
                </span>
              </td>
              <td><span className={confClass(event.confidenceScore)}>{event.confidenceScore?.toFixed(2)}</span></td>
              <td>
                <span className={`badge ${STATUS_BADGE[event.status] || 'badge-dim'}`}>
                  {event.status}
                </span>
              </td>
            </tr>
          ))}
        </tbody>
      </table>

      {sorted.length === 0 && (
        <div className="panel" style={{ textAlign: 'center', padding: '32px', marginTop: '12px' }}>
          <div className="mono" style={{ fontSize: '12px', color: 'var(--bone-dim)' }}>
            No events match the current filter
          </div>
        </div>
      )}
    </div>
  )
}
