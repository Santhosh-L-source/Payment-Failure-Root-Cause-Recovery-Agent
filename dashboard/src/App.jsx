import { useState } from 'react'
import MetricsOverview from './components/MetricsOverview'
import RecoveryRateChart from './components/RecoveryRateChart'
import TimeToRecovery from './components/TimeToRecovery'
import EventsTable from './components/EventsTable'
import EventDetail from './components/EventDetail'
import ExceptionList from './components/ExceptionList'
import RevenueImpact from './components/RevenueImpact'
import LiveSimulation from './components/LiveSimulation'
import AgentChat from './components/AgentChat'

const NAV_ITEMS = [
  { id: 'overview', label: 'Overview' },
  { id: 'simulate', label: 'Live Agent', tag: 'ACTIVE' },
  { id: 'events', label: 'Events' },
  { id: 'exceptions', label: 'Exceptions' }
]

export default function App() {
  const [activeView, setActiveView] = useState('overview')
  const [selectedEvent, setSelectedEvent] = useState(null)

  return (
    <div className="shell">
      <aside className="sidebar">
        <div className="brand">
          <div className="brand-mark"><span className="dot"></span>Payment Recovery</div>
          <div className="brand-sub">Root-cause &amp; recovery agent</div>
        </div>

        <nav>
          {NAV_ITEMS.map(item => (
            <button
              key={item.id}
              onClick={() => { setActiveView(item.id); setSelectedEvent(null) }}
              className={activeView === item.id ? 'active' : ''}
            >
              {item.label}
              {item.tag && <span className="nav-tag">{item.tag}</span>}
            </button>
          ))}
        </nav>

        <div className="sidebar-foot">
          System status
          <div className="pulse-status"><span className="pulse-dot"></span>Agent active</div>
        </div>
      </aside>

      <main>
        {activeView === 'overview' && (
          <>
            <div className="page-head">
              <div className="eyebrow">Ledger — Live</div>
              <h1 className="page-title">Recovery Overview</h1>
              <div className="page-sub">Every failed payment, diagnosed and acted on in real time</div>
            </div>
            <RevenueImpact />
            <MetricsOverview />
            <div className="grid2">
              <RecoveryRateChart />
              <TimeToRecovery />
            </div>
          </>
        )}

        {activeView === 'simulate' && (
          <>
            <div className="page-head">
              <div className="eyebrow">Agent — Real-time</div>
              <h1 className="page-title">Live Agent</h1>
              <div className="page-sub">Watch the recovery agent diagnose and act on payment failures in real-time</div>
            </div>
            <LiveSimulation />
          </>
        )}

        {activeView === 'events' && !selectedEvent && (
          <>
            <div className="page-head">
              <div className="eyebrow">Event log</div>
              <h1 className="page-title">Payment Events</h1>
              <div className="page-sub">All classified payment failure events and their recovery status</div>
            </div>
            <EventsTable onSelectEvent={setSelectedEvent} />
          </>
        )}

        {activeView === 'events' && selectedEvent && (
          <EventDetail event={selectedEvent} onBack={() => setSelectedEvent(null)} />
        )}

        {activeView === 'exceptions' && (
          <>
            <div className="page-head">
              <div className="eyebrow">Manual review</div>
              <h1 className="page-title">Exception Queue</h1>
              <div className="page-sub">Low-confidence classifications requiring manual review</div>
            </div>
            <ExceptionList />
          </>
        )}
      </main>

      <AgentChat />
    </div>
  )
}
