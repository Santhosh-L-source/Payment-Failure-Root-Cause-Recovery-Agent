export const mockMetrics = {
  totalFailures: 75,
  overallRecoveryRate: 37.3,
  avgTimeToRecovery: 14.2,
  pendingManualReview: 18,
  revenueRecovered: 485000,
  revenuePending: 512000,
  revenueAtRisk: 270000,
  topRecoveryActions: [
    { action: 'SILENT_AUTO_RETRY', count: 12, successRate: 0.71 },
    { action: 'WHATSAPP_RETRY_NUDGE', count: 15, successRate: 0.50 },
    { action: 'WHATSAPP_ALTERNATE_METHOD', count: 15, successRate: 0.37 },
    { action: 'SCHEDULE_PAYDAY_REMINDER', count: 8, successRate: 0.25 }
  ],
  recoveryRateByBucket: [
    { bucket: 'BANK_DECLINE', rate: 30.0, count: 15, recovered: 4 },
    { bucket: 'USER_ERROR', rate: 53.3, count: 15, recovered: 8 },
    { bucket: 'TECHNICAL_FAILURE', rate: 58.3, count: 12, recovered: 7 },
    { bucket: 'INSUFFICIENT_FUNDS', rate: 25.0, count: 8, recovered: 2 },
    { bucket: 'FRAUD_RISK', rate: 0, count: 5, recovered: 0 }
  ],
  timeToRecoveryByBucket: [
    { bucket: 'BANK_DECLINE', avgMinutes: 42.3 },
    { bucket: 'USER_ERROR', avgMinutes: 4.7 },
    { bucket: 'TECHNICAL_FAILURE', avgMinutes: 2.1 },
    { bucket: 'INSUFFICIENT_FUNDS', avgMinutes: 4320 },
    { bucket: 'FRAUD_RISK', avgMinutes: null }
  ],
  bucketDistribution: [
    { name: 'Bank Decline', value: 15, bucket: 'BANK_DECLINE' },
    { name: 'User Error', value: 15, bucket: 'USER_ERROR' },
    { name: 'Technical Failure', value: 12, bucket: 'TECHNICAL_FAILURE' },
    { name: 'Insufficient Funds', value: 8, bucket: 'INSUFFICIENT_FUNDS' },
    { name: 'Fraud Risk', value: 5, bucket: 'FRAUD_RISK' }
  ]
}

export const mockEvents = [
  {
    eventId: 'evt_a1b2c3d4-e5f6-7890-abcd-ef1234567890',
    merchantId: 'merch_razorpay_001',
    customerId: 'cust_9f8e7d6c',
    amount: 2499.00,
    paymentMethod: 'UPI',
    errorCode: 'UPI_TRANSACTION_DECLINED',
    failureTimestamp: '2026-08-25T10:23:45Z',
    timeOfDay: 'morning',
    retryCount: 0,
    deviceType: 'mobile',
    networkSignal: 'good',
    otpAttempts: null,
    riskScore: 0.12,
    predictedBucket: 'BANK_DECLINE',
    confidenceScore: 0.89,
    reasoningText: 'UPI_TRANSACTION_DECLINED with risk_score=0.12, no OTP attempts, network_signal=good indicates issuer-side rejection.',
    recommendedAction: 'WHATSAPP_ALTERNATE_METHOD',
    status: 'RECOVERED',
    actionTaken: 'WHATSAPP_ALTERNATE_METHOD',
    retrySuccess: true,
    retryTimestamp: '2026-08-25T10:42:12Z'
  },
  {
    eventId: 'evt_b2c3d4e5-f6a7-8901-bcde-f23456789012',
    merchantId: 'merch_razorpay_002',
    customerId: 'cust_3a4b5c6d',
    amount: 15000.00,
    paymentMethod: 'card',
    errorCode: 'CARD_CVV_MISMATCH',
    failureTimestamp: '2026-08-25T09:15:30Z',
    timeOfDay: 'morning',
    retryCount: 1,
    deviceType: 'desktop',
    networkSignal: 'good',
    otpAttempts: 2,
    riskScore: 0.08,
    predictedBucket: 'USER_ERROR',
    confidenceScore: 0.94,
    reasoningText: 'CARD_CVV_MISMATCH with otp_attempts=2, retry_count=1, low risk_score=0.08 clearly indicates customer input error.',
    recommendedAction: 'WHATSAPP_RETRY_NUDGE',
    status: 'RECOVERED',
    actionTaken: 'WHATSAPP_RETRY_NUDGE',
    retrySuccess: true,
    retryTimestamp: '2026-08-25T09:19:55Z'
  },
  {
    eventId: 'evt_c3d4e5f6-a7b8-9012-cdef-345678901234',
    merchantId: 'merch_razorpay_001',
    customerId: 'cust_7e8f9a0b',
    amount: 899.00,
    paymentMethod: 'netbanking',
    errorCode: 'GATEWAY_TIMEOUT',
    failureTimestamp: '2026-08-25T14:45:00Z',
    timeOfDay: 'afternoon',
    retryCount: 0,
    deviceType: 'mobile',
    networkSignal: 'poor',
    otpAttempts: null,
    riskScore: 0.05,
    predictedBucket: 'TECHNICAL_FAILURE',
    confidenceScore: 0.92,
    reasoningText: 'GATEWAY_TIMEOUT with network_signal=poor, no user error markers, risk_score=0.05 indicates infrastructure issue.',
    recommendedAction: 'SILENT_AUTO_RETRY',
    status: 'RECOVERED',
    actionTaken: 'SILENT_AUTO_RETRY',
    retrySuccess: true,
    retryTimestamp: '2026-08-25T14:47:15Z'
  },
  {
    eventId: 'evt_d4e5f6a7-b8c9-0123-defa-456789012345',
    merchantId: 'merch_razorpay_003',
    customerId: 'cust_1b2c3d4e',
    amount: 45000.00,
    paymentMethod: 'card',
    errorCode: 'INSUFFICIENT_BALANCE',
    failureTimestamp: '2026-08-25T11:30:22Z',
    timeOfDay: 'morning',
    retryCount: 0,
    deviceType: 'mobile',
    networkSignal: 'good',
    otpAttempts: 1,
    riskScore: 0.15,
    predictedBucket: 'INSUFFICIENT_FUNDS',
    confidenceScore: 0.97,
    reasoningText: 'INSUFFICIENT_BALANCE decline code is explicit low-balance indicator. risk_score=0.15 rules out fraud.',
    recommendedAction: 'SCHEDULE_PAYDAY_REMINDER',
    status: 'PENDING',
    actionTaken: 'SCHEDULE_PAYDAY_REMINDER',
    retrySuccess: false,
    retryTimestamp: null
  },
  {
    eventId: 'evt_e5f6a7b8-c9d0-1234-efab-567890123456',
    merchantId: 'merch_razorpay_002',
    customerId: 'cust_5f6a7b8c',
    amount: 8750.00,
    paymentMethod: 'UPI',
    errorCode: 'TRANSACTION_NOT_PERMITTED',
    failureTimestamp: '2026-08-25T02:14:33Z',
    timeOfDay: 'night',
    retryCount: 4,
    deviceType: 'mobile',
    networkSignal: 'good',
    otpAttempts: null,
    riskScore: 0.82,
    predictedBucket: 'FRAUD_RISK',
    confidenceScore: 0.88,
    reasoningText: 'risk_score=0.82 exceeds threshold, retry_count=4 indicates velocity, time_of_day=night adds to fraud pattern.',
    recommendedAction: 'MANUAL_REVIEW_NO_ACTION',
    status: 'MANUAL_REVIEW',
    actionTaken: 'MANUAL_REVIEW_NO_ACTION',
    retrySuccess: false,
    retryTimestamp: null
  },
  {
    eventId: 'evt_f6a7b8c9-d0e1-2345-fabc-678901234567',
    merchantId: 'merch_razorpay_001',
    customerId: 'cust_2c3d4e5f',
    amount: 3200.00,
    paymentMethod: 'wallet',
    errorCode: 'SESSION_EXPIRED',
    failureTimestamp: '2026-08-25T16:05:11Z',
    timeOfDay: 'afternoon',
    retryCount: 0,
    deviceType: 'desktop',
    networkSignal: 'good',
    otpAttempts: 3,
    riskScore: 0.10,
    predictedBucket: 'USER_ERROR',
    confidenceScore: 0.85,
    reasoningText: 'SESSION_EXPIRED with otp_attempts=3 indicates repeated user input failures leading to session timeout.',
    recommendedAction: 'WHATSAPP_RETRY_NUDGE',
    status: 'ACTION_TAKEN',
    actionTaken: 'WHATSAPP_RETRY_NUDGE',
    retrySuccess: false,
    retryTimestamp: null
  },
  {
    eventId: 'evt_a7b8c9d0-e1f2-3456-abcd-789012345678',
    merchantId: 'merch_razorpay_003',
    customerId: 'cust_8d9e0f1a',
    amount: 1250.00,
    paymentMethod: 'UPI',
    errorCode: 'UPI_PSP_ERROR',
    failureTimestamp: '2026-08-25T13:22:08Z',
    timeOfDay: 'afternoon',
    retryCount: 1,
    deviceType: 'mobile',
    networkSignal: 'dropped',
    otpAttempts: null,
    riskScore: 0.20,
    predictedBucket: 'TECHNICAL_FAILURE',
    confidenceScore: 0.55,
    reasoningText: 'UPI_PSP_ERROR with network_signal=dropped suggests technical issue, but retry_count=1 creates ambiguity with user error.',
    recommendedAction: 'MANUAL_REVIEW_NO_ACTION',
    status: 'MANUAL_REVIEW',
    actionTaken: 'MANUAL_REVIEW_NO_ACTION',
    retrySuccess: false,
    retryTimestamp: null
  },
  {
    eventId: 'evt_b8c9d0e1-f2a3-4567-bcde-890123456789',
    merchantId: 'merch_razorpay_002',
    customerId: 'cust_4e5f6a7b',
    amount: 6500.00,
    paymentMethod: 'card',
    errorCode: 'DO_NOT_HONOR',
    failureTimestamp: '2026-08-25T08:45:19Z',
    timeOfDay: 'morning',
    retryCount: 0,
    deviceType: 'desktop',
    networkSignal: 'good',
    otpAttempts: 1,
    riskScore: 0.35,
    predictedBucket: 'BANK_DECLINE',
    confidenceScore: 0.72,
    reasoningText: 'DO_NOT_HONOR is issuer decline code, network_signal=good, single otp_attempt indicates bank rejection, not user error.',
    recommendedAction: 'WHATSAPP_ALTERNATE_METHOD',
    status: 'ACTION_TAKEN',
    actionTaken: 'WHATSAPP_ALTERNATE_METHOD',
    retrySuccess: false,
    retryTimestamp: null
  },
  {
    eventId: 'evt_c9d0e1f2-a3b4-5678-cdef-901234567890',
    merchantId: 'merch_razorpay_001',
    customerId: 'cust_6a7b8c9d',
    amount: 22000.00,
    paymentMethod: 'netbanking',
    errorCode: 'BANK_SERVER_DOWN',
    failureTimestamp: '2026-08-25T17:30:44Z',
    timeOfDay: 'evening',
    retryCount: 2,
    deviceType: 'mobile',
    networkSignal: 'good',
    otpAttempts: null,
    riskScore: 0.04,
    predictedBucket: 'TECHNICAL_FAILURE',
    confidenceScore: 0.96,
    reasoningText: 'BANK_SERVER_DOWN with good network_signal, zero risk, no OTP attempts — clear infrastructure failure on bank side.',
    recommendedAction: 'SILENT_AUTO_RETRY',
    status: 'RECOVERED',
    actionTaken: 'SILENT_AUTO_RETRY',
    retrySuccess: true,
    retryTimestamp: '2026-08-25T17:35:02Z'
  },
  {
    eventId: 'evt_d0e1f2a3-b4c5-6789-defa-012345678901',
    merchantId: 'merch_razorpay_003',
    customerId: 'cust_0f1a2b3c',
    amount: 499.00,
    paymentMethod: 'UPI',
    errorCode: 'WRONG_OTP',
    failureTimestamp: '2026-08-25T12:10:55Z',
    timeOfDay: 'afternoon',
    retryCount: 2,
    deviceType: 'mobile',
    networkSignal: 'good',
    otpAttempts: 3,
    riskScore: 0.22,
    predictedBucket: 'USER_ERROR',
    confidenceScore: 0.91,
    reasoningText: 'WRONG_OTP error with otp_attempts=3 and retry_count=2 clearly indicates repeated customer authentication failures.',
    recommendedAction: 'WHATSAPP_RETRY_NUDGE',
    status: 'RECOVERED',
    actionTaken: 'WHATSAPP_RETRY_NUDGE',
    retrySuccess: true,
    retryTimestamp: '2026-08-25T12:18:30Z'
  }
]

export const mockExceptions = [
  ...mockEvents.filter(e => e.confidenceScore < 0.6),
  {
    eventId: 'evt_exc1-amb1-0001-aaaa-111111111111',
    merchantId: 'merch_razorpay_002',
    customerId: 'cust_exc_001',
    amount: 12400.00,
    paymentMethod: 'netbanking',
    errorCode: 'OTP_INCORRECT',
    failureTimestamp: '2026-08-25T21:14:00Z',
    timeOfDay: 'night',
    retryCount: 2,
    deviceType: 'mobile',
    networkSignal: 'poor',
    otpAttempts: 2,
    riskScore: 0.28,
    predictedBucket: 'USER_ERROR',
    confidenceScore: 0.47,
    reasoningText: 'OTP_INCORRECT with network_signal=poor creates ambiguity — possible network drop during OTP delivery vs. actual user misentry.',
    recommendedAction: 'MANUAL_REVIEW_NO_ACTION',
    status: 'MANUAL_REVIEW',
    actionTaken: 'MANUAL_REVIEW_NO_ACTION',
    retrySuccess: false,
    retryTimestamp: null
  },
  {
    eventId: 'evt_exc2-amb2-0002-bbbb-222222222222',
    merchantId: 'merch_razorpay_003',
    customerId: 'cust_exc_002',
    amount: 34500.00,
    paymentMethod: 'card',
    errorCode: 'PAYMENT_DECLINED',
    failureTimestamp: '2026-08-25T11:45:22Z',
    timeOfDay: 'morning',
    retryCount: 0,
    deviceType: 'desktop',
    networkSignal: 'good',
    otpAttempts: null,
    riskScore: 0.52,
    predictedBucket: 'BANK_DECLINE',
    confidenceScore: 0.43,
    reasoningText: 'PAYMENT_DECLINED with borderline risk_score=0.52 — could be issuer decline or early fraud signal. Insufficient data to distinguish.',
    recommendedAction: 'MANUAL_REVIEW_NO_ACTION',
    status: 'MANUAL_REVIEW',
    actionTaken: 'MANUAL_REVIEW_NO_ACTION',
    retrySuccess: false,
    retryTimestamp: null
  },
  {
    eventId: 'evt_exc3-amb3-0003-cccc-333333333333',
    merchantId: 'merch_razorpay_001',
    customerId: 'cust_exc_003',
    amount: 7800.00,
    paymentMethod: 'UPI',
    errorCode: 'GATEWAY_ERROR',
    failureTimestamp: '2026-08-25T19:30:55Z',
    timeOfDay: 'evening',
    retryCount: 2,
    deviceType: 'mobile',
    networkSignal: 'good',
    otpAttempts: 1,
    riskScore: 0.38,
    predictedBucket: 'TECHNICAL_FAILURE',
    confidenceScore: 0.51,
    reasoningText: 'GATEWAY_ERROR typically technical, but network_signal=good and otp_attempts=1 suggest possible user-side abort during processing.',
    recommendedAction: 'MANUAL_REVIEW_NO_ACTION',
    status: 'MANUAL_REVIEW',
    actionTaken: 'MANUAL_REVIEW_NO_ACTION',
    retrySuccess: false,
    retryTimestamp: null
  },
  {
    eventId: 'evt_exc4-amb4-0004-dddd-444444444444',
    merchantId: 'merch_razorpay_002',
    customerId: 'cust_exc_004',
    amount: 2100.00,
    paymentMethod: 'wallet',
    errorCode: 'SESSION_EXPIRED',
    failureTimestamp: '2026-08-25T03:05:18Z',
    timeOfDay: 'late_night',
    retryCount: 1,
    deviceType: 'tablet',
    networkSignal: 'dropped',
    otpAttempts: 0,
    riskScore: 0.19,
    predictedBucket: 'USER_ERROR',
    confidenceScore: 0.44,
    reasoningText: 'SESSION_EXPIRED at late_night with network_signal=dropped — unclear if user abandoned or connectivity loss caused timeout.',
    recommendedAction: 'MANUAL_REVIEW_NO_ACTION',
    status: 'MANUAL_REVIEW',
    actionTaken: 'MANUAL_REVIEW_NO_ACTION',
    retrySuccess: false,
    retryTimestamp: null
  }
]

// --- Chat mock responses ---

const CHAT_RESPONSES = {
  upi: {
    reply: "UPI failures are primarily driven by two factors: issuer-side declines (42%) and PSP errors during peak hours (31%). The top error codes are UPI_TRANSACTION_DECLINED and UPI_PSP_ERROR. I recommend enabling silent auto-retry for PSP errors with a 30-second delay — our data shows 71% success on first retry for this category.",
    dataContext: { topErrorCodes: ['UPI_TRANSACTION_DECLINED', 'UPI_PSP_ERROR', 'UPI_TIMEOUT'], failureRate: '12.3%', peakHours: '10am-12pm, 6pm-8pm' }
  },
  follow: {
    reply: "Based on current data, 23 customers have pending recovery actions. Priority follow-ups:\n\n1. cust_1b2c3d4e — ₹45,000 insufficient funds, payday reminder scheduled for 28th\n2. cust_2c3d4e5f — ₹3,200 session expired, retry nudge sent 2hrs ago, no response\n3. cust_4e5f6a7b — ₹6,500 bank decline, alternate method suggested yesterday\n\nThe highest ROI follow-up is customer #1 — large amount with high likelihood of conversion post-payday.",
    dataContext: { pendingActions: 23, highPriority: 3, estimatedRecovery: '₹54,700' }
  },
  working: {
    reply: "Best performing recovery actions this week:\n\n1. Silent Auto-Retry for technical failures: 71.4% success rate, ₹89,200 recovered\n2. WhatsApp Retry Nudge for user errors: 62.1% success rate, ₹1,23,400 recovered\n3. Alternate Method suggestions for bank declines: 28.3% success rate, ₹62,850 recovered\n\nThe retry nudge within 5 minutes of failure has 3x the conversion rate vs. nudges sent after 1 hour. Timing is the strongest predictor.",
    dataContext: { topAction: 'SILENT_AUTO_RETRY', successRate: '71.4%', timingInsight: '<5min nudge = 3x conversion' }
  },
  fraud: {
    reply: "Currently 5 events flagged as FRAUD_RISK in manual review. All have risk_score > 0.7 and show velocity patterns (multiple payment methods in short windows). No recovery actions are being taken — these are compliance-gated. Key signals: late_night time_of_day, retry_count > 3, risk_score range 0.75-0.98. I'd recommend escalating cust_5f6a7b8c to the fraud team — they show the strongest velocity signal.",
    dataContext: { flaggedCount: 5, riskScoreRange: '0.75-0.98', recommendation: 'Escalate cust_5f6a7b8c' }
  },
  default: {
    reply: "I can help you understand payment failures, recovery metrics, and customer follow-ups. Try asking about:\n• Why specific payment methods are failing\n• Which customers to follow up with\n• Which recovery actions are most effective\n• Fraud risk patterns\n• Specific event classifications",
    dataContext: null
  }
}

export function mockChatResponse(message) {
  const lower = message.toLowerCase()
  if (lower.includes('upi') || lower.includes('payment') && lower.includes('fail')) return CHAT_RESPONSES.upi
  if (lower.includes('follow') || lower.includes('who') || lower.includes('customer')) return CHAT_RESPONSES.follow
  if (lower.includes('working') || lower.includes('best') || lower.includes('effective')) return CHAT_RESPONSES.working
  if (lower.includes('fraud') || lower.includes('risk') || lower.includes('suspicious')) return CHAT_RESPONSES.fraud
  return CHAT_RESPONSES.default
}

// --- Simulation mock ---

const SIM_SCENARIOS = [
  { paymentMethod: 'UPI', errorCode: 'UPI_TRANSACTION_DECLINED', predictedBucket: 'BANK_DECLINE', confidenceScore: 0.87, actionTaken: 'WHATSAPP_ALTERNATE_METHOD', reasoningText: 'UPI decline with low risk_score=0.15, no OTP errors — issuer-side rejection confirmed.', recovered: true },
  { paymentMethod: 'card', errorCode: 'CVV_MISMATCH', predictedBucket: 'USER_ERROR', confidenceScore: 0.92, actionTaken: 'WHATSAPP_RETRY_NUDGE', reasoningText: 'CVV_MISMATCH with otp_attempts=2 on good network — clear customer input error.', recovered: true },
  { paymentMethod: 'netbanking', errorCode: 'GATEWAY_TIMEOUT', predictedBucket: 'TECHNICAL_FAILURE', confidenceScore: 0.90, actionTaken: 'SILENT_AUTO_RETRY', reasoningText: 'GATEWAY_TIMEOUT with network_signal=poor, zero OTP attempts — infrastructure failure.', recovered: true },
  { paymentMethod: 'card', errorCode: 'INSUFFICIENT_FUNDS_ERROR', predictedBucket: 'INSUFFICIENT_FUNDS', confidenceScore: 0.95, actionTaken: 'SCHEDULE_PAYDAY_REMINDER', reasoningText: 'Explicit INSUFFICIENT_FUNDS_ERROR decline code, high amount=₹32,000.', recovered: false },
  { paymentMethod: 'UPI', errorCode: 'HIGH_RISK_SCORE', predictedBucket: 'FRAUD_RISK', confidenceScore: 0.88, actionTaken: 'MANUAL_REVIEW_NO_ACTION', reasoningText: 'risk_score=0.85 exceeds threshold, retry_count=5 indicates velocity pattern.', recovered: false },
  { paymentMethod: 'wallet', errorCode: 'SESSION_EXPIRED', predictedBucket: 'USER_ERROR', confidenceScore: 0.78, actionTaken: 'WHATSAPP_RETRY_NUDGE', reasoningText: 'SESSION_EXPIRED with otp_attempts=3, good network — user-side timeout.', recovered: true },
  { paymentMethod: 'card', errorCode: 'PAYMENT_DECLINED', predictedBucket: 'BANK_DECLINE', confidenceScore: 0.82, actionTaken: 'WHATSAPP_ALTERNATE_METHOD', reasoningText: 'PAYMENT_DECLINED with no user error markers, retry_count=0.', recovered: false },
  { paymentMethod: 'UPI', errorCode: 'NETWORK_TIMEOUT', predictedBucket: 'TECHNICAL_FAILURE', confidenceScore: 0.88, actionTaken: 'SILENT_AUTO_RETRY', reasoningText: 'NETWORK_TIMEOUT with network_signal=dropped — clear connectivity failure.', recovered: true },
  { paymentMethod: 'netbanking', errorCode: 'OTP_INCORRECT', predictedBucket: 'USER_ERROR', confidenceScore: 0.52, actionTaken: 'MANUAL_REVIEW_NO_ACTION', reasoningText: 'OTP_INCORRECT but network_signal=poor introduces ambiguity — possible network drop during OTP entry.', recovered: false },
  { paymentMethod: 'card', errorCode: 'ISSUER_UNAVAILABLE', predictedBucket: 'BANK_DECLINE', confidenceScore: 0.91, actionTaken: 'WHATSAPP_ALTERNATE_METHOD', reasoningText: 'ISSUER_UNAVAILABLE is clear issuer-side refusal, good network, no user errors.', recovered: true },
]

export function mockSimulateEvent() {
  const scenario = SIM_SCENARIOS[Math.floor(Math.random() * SIM_SCENARIOS.length)]
  const amount = Math.floor(200 + Math.random() * 48000)
  return {
    ...scenario,
    amount,
    eventId: crypto.randomUUID(),
    timestamp: new Date().toISOString()
  }
}
