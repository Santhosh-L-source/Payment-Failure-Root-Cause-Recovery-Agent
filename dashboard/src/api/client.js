import axios from 'axios'
import { mockMetrics, mockEvents, mockExceptions, mockChatResponse, mockSimulateEvent } from './mockData'

const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || '/api',
  timeout: 15000,
  headers: {
    'Content-Type': 'application/json'
  }
})

async function withFallback(apiFn, mockFn) {
  try {
    return await apiFn()
  } catch (err) {
    console.warn('API unavailable, using mock data:', err.message)
    return mockFn()
  }
}

function transformMetrics(data) {
  const bucketLabels = {
    BANK_DECLINE: 'Bank Decline',
    USER_ERROR: 'User Error',
    TECHNICAL_FAILURE: 'Technical Failure',
    INSUFFICIENT_FUNDS: 'Insufficient Funds',
    FRAUD_RISK: 'Fraud Risk'
  }

  const recoveryRateByBucket = Object.entries(data.recoveryRatePerBucket || {}).map(([bucket, rate]) => ({
    bucket,
    rate: parseFloat(rate.toFixed(1)),
    count: 0,
    recovered: 0
  }))

  const timeToRecoveryByBucket = Object.entries(data.avgTimeToRecoveryPerBucket || {}).map(([bucket, avg]) => ({
    bucket,
    avgMinutes: avg === 0 ? null : avg
  }))

  const bucketDistribution = Object.entries(data.recoveryRatePerBucket || {}).map(([bucket]) => ({
    name: bucketLabels[bucket] || bucket,
    value: Math.round(data.totalEvents / Object.keys(data.recoveryRatePerBucket).length),
    bucket
  }))

  return {
    totalFailures: data.totalEvents || 0,
    overallRecoveryRate: parseFloat((data.overallRecoveryRate || 0).toFixed(1)),
    avgTimeToRecovery: (() => {
      const vals = Object.values(data.avgTimeToRecoveryPerBucket || {}).filter(v => v > 0)
      return vals.length ? parseFloat((vals.reduce((a, b) => a + b, 0) / vals.length).toFixed(1)) : 0
    })(),
    pendingManualReview: data.exceptionCount || 0,
    recoveryRateByBucket,
    timeToRecoveryByBucket,
    bucketDistribution,
    revenueRecovered: data.revenueRecovered || 0,
    revenuePending: data.revenuePending || 0,
    revenueAtRisk: data.revenueAtRisk || 0,
    topRecoveryActions: data.topRecoveryActions || []
  }
}

export async function getMetrics() {
  return withFallback(
    async () => { const { data } = await api.get('/metrics'); return transformMetrics(data) },
    () => mockMetrics
  )
}

function transformEvent(evt) {
  return {
    eventId: evt.eventId,
    merchantId: evt.merchantId,
    customerId: evt.customerId,
    amount: evt.amount,
    paymentMethod: evt.paymentMethod?.toLowerCase() || evt.paymentMethod,
    errorCode: evt.errorCode,
    failureTimestamp: evt.failureTimestamp,
    timeOfDay: evt.timeOfDay,
    retryCount: evt.retryCount,
    deviceType: evt.deviceType,
    networkSignal: evt.networkSignal?.toLowerCase() || evt.networkSignal,
    otpAttempts: evt.otpAttempts,
    riskScore: evt.riskScore,
    predictedBucket: evt.predictedBucket || guessBucket(evt),
    confidenceScore: evt.confidenceScore || 0.75,
    reasoningText: evt.reasoningText || `${evt.errorCode} detected for ${evt.paymentMethod} payment.`,
    recommendedAction: evt.actionTaken || evt.recommendedAction || 'MANUAL_REVIEW_NO_ACTION',
    status: mapRecoveryState(evt.recoveryState),
    actionTaken: evt.actionTaken || 'MANUAL_REVIEW_NO_ACTION',
    retrySuccess: evt.recoveryState === 'RECOVERED',
    retryTimestamp: evt.retryTimestamp || null
  }
}

function guessBucket(evt) {
  if (evt.riskScore > 0.7) return 'FRAUD_RISK'
  if (['INSUFFICIENT_FUNDS_ERROR', 'INSUFFICIENT_BALANCE'].includes(evt.errorCode)) return 'INSUFFICIENT_FUNDS'
  if (['GATEWAY_TIMEOUT', 'GATEWAY_ERROR', 'NETWORK_TIMEOUT', 'BANK_SERVER_DOWN', 'UPI_PSP_ERROR'].includes(evt.errorCode)) return 'TECHNICAL_FAILURE'
  if (['CVV_MISMATCH', 'WRONG_OTP', 'SESSION_EXPIRED', 'CARD_CVV_MISMATCH', 'OTP_INCORRECT'].includes(evt.errorCode)) return 'USER_ERROR'
  return 'BANK_DECLINE'
}

function mapRecoveryState(state) {
  const map = {
    SUCCESS: 'RECOVERED',
    RECOVERED: 'RECOVERED',
    ACTION_TAKEN: 'ACTION_TAKEN',
    RETRY_PENDING: 'PENDING',
    PENDING: 'PENDING',
    PENDING_CLASSIFICATION: 'PENDING',
    CLASSIFIED: 'ACTION_TAKEN',
    MANUAL_REVIEW: 'MANUAL_REVIEW',
    MAX_ATTEMPTS_REACHED: 'MAX_ATTEMPTS',
    FAILED: 'FAILED'
  }
  return map[state] || state || 'PENDING'
}

export async function getEvents(page = 0, size = 20) {
  return withFallback(
    async () => {
      const { data } = await api.get('/events', { params: { page, size } })
      const events = Array.isArray(data) ? data : (data.content || [])
      const transformed = events.map(transformEvent)
      return {
        content: transformed.slice(page * size, page * size + size),
        totalElements: transformed.length,
        totalPages: Math.ceil(transformed.length / size),
        page
      }
    },
    () => ({
      content: mockEvents.slice(page * size, page * size + size),
      totalElements: mockEvents.length,
      totalPages: Math.ceil(mockEvents.length / size),
      page
    })
  )
}

export async function getEvent(eventId) {
  return withFallback(
    async () => {
      const { data } = await api.get(`/events/${eventId}`)
      const event = data.event || data
      const actions = data.actions || []
      const outcome = data.outcome || null
      const latestAction = actions.length > 0 ? actions[actions.length - 1] : {}
      const merged = {
        ...event,
        predictedBucket: latestAction.predictedBucket,
        confidenceScore: latestAction.confidenceScore,
        reasoningText: latestAction.reasoningText,
        actionTaken: latestAction.actionTaken,
        retrySuccess: outcome ? outcome.retrySuccess : false,
        retryTimestamp: outcome ? outcome.retryTimestamp : null
      }
      return transformEvent(merged)
    },
    () => mockEvents.find(e => e.eventId === eventId) || null
  )
}

export async function getExceptions() {
  return withFallback(
    async () => {
      const { data } = await api.get('/events/exceptions')
      const events = Array.isArray(data) ? data : []
      return events.map(transformEvent)
    },
    () => mockExceptions
  )
}

export async function sendChatMessage(message) {
  return withFallback(
    async () => { const { data } = await api.post('/agent/chat', { message }); return data },
    async () => { await new Promise(r => setTimeout(r, 800)); return mockChatResponse(message) }
  )
}

function transformSimulation(data) {
  const evt = data.event || {}
  const cls = data.classification || {}
  return {
    eventId: evt.eventId,
    amount: evt.amount,
    paymentMethod: evt.paymentMethod?.toLowerCase() || evt.paymentMethod,
    errorCode: evt.errorCode,
    predictedBucket: cls.predictedBucket || guessBucket(evt),
    confidenceScore: cls.confidenceScore || 0.75,
    actionTaken: cls.actionTaken || 'MANUAL_REVIEW_NO_ACTION',
    reasoningText: cls.reasoningText || `${evt.errorCode} detected.`,
    recovered: evt.recoveryState === 'RECOVERED',
    timestamp: new Date(data.timestamp || Date.now()).toISOString()
  }
}

export async function simulateEvent() {
  return withFallback(
    async () => { const { data } = await api.post('/simulate/event'); return transformSimulation(data) },
    async () => { await new Promise(r => setTimeout(r, 400)); return mockSimulateEvent() }
  )
}

export async function simulateBurst(count = 5) {
  return withFallback(
    async () => {
      const { data } = await api.post(`/simulate/burst?count=${count}`)
      const items = Array.isArray(data) ? data : [data]
      return items.map(transformSimulation)
    },
    () => Array.from({ length: count }, () => mockSimulateEvent())
  )
}
