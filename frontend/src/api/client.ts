// Thin fetch wrapper + typed calls to the backend services. Plain fetch, no
// axios/react-query - this is a small enough app that a couple of functions
// cover everything the UI needs.

const APPLICATION_SERVICE_URL = import.meta.env.VITE_APPLICATION_SERVICE_URL
const ALLOCATION_SERVICE_URL = import.meta.env.VITE_ALLOCATION_SERVICE_URL
const SCORING_SERVICE_URL = import.meta.env.VITE_SCORING_SERVICE_URL
const NOTIFY_SERVICE_URL = import.meta.env.VITE_NOTIFY_SERVICE_URL

async function request<T>(url: string, options: RequestInit = {}): Promise<T> {
  const response = await fetch(url, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...options.headers,
    },
  })

  if (!response.ok) {
    const text = await response.text()
    throw new Error(`Request to ${url} failed with status ${response.status}: ${text}`)
  }

  // Some endpoints return a JSON body; a couple (like the resolve endpoint
  // elsewhere in the system) don't - guard against an empty body either way.
  const text = await response.text()
  return (text ? JSON.parse(text) : undefined) as T
}

export interface Candidate {
  id: number
  fullName: string
  email: string
  phone: string
  districtPreference: string
  accessibilityNeeds: boolean
}

export interface Payment {
  id: number
  candidateId: number
  idempotencyKey: string
  amountPaise: number
  status: string
  newlyCreated: boolean
}

export interface Objection {
  id: number
  candidateId: number
  questionId: string
  reason: string
  status: string
}

export interface AdmitCardVerifyResult {
  status: string
  candidateId?: number
  version?: number
}

export function registerCandidate(input: {
  fullName: string
  email: string
  phone: string
  districtPreference: string
  accessibilityNeeds: boolean
}): Promise<Candidate> {
  return request<Candidate>(`${APPLICATION_SERVICE_URL}/api/candidates`, {
    method: 'POST',
    body: JSON.stringify(input),
  })
}

export function payExamFee(candidateId: number, idempotencyKey: string): Promise<Payment> {
  return request<Payment>(`${APPLICATION_SERVICE_URL}/api/candidates/${candidateId}/payments`, {
    method: 'POST',
    headers: { 'Idempotency-Key': idempotencyKey },
  })
}

export function fileObjection(candidateId: number, questionId: string, reason: string): Promise<Objection> {
  return request<Objection>(`${APPLICATION_SERVICE_URL}/api/candidates/${candidateId}/objections`, {
    method: 'POST',
    body: JSON.stringify({ questionId, reason }),
  })
}

export function getCandidate(candidateId: number): Promise<Candidate> {
  return request<Candidate>(`${APPLICATION_SERVICE_URL}/api/candidates/${candidateId}`)
}

export interface Refund {
  id: number
  candidateId: number
  objectionId: number
  amountPaise: number
  status: string
}

export interface ObjectionResolution {
  objection: Objection
  refund: Refund | null
}

export function resolveObjection(objectionId: number, upheld: boolean, idempotencyKey: string): Promise<ObjectionResolution> {
  return request<ObjectionResolution>(`${APPLICATION_SERVICE_URL}/api/objections/${objectionId}/resolve`, {
    method: 'POST',
    headers: { 'Idempotency-Key': idempotencyKey },
    body: JSON.stringify({ upheld }),
  })
}

export function verifyAdmitCard(qrToken: string): Promise<AdmitCardVerifyResult> {
  return request<AdmitCardVerifyResult>(`${ALLOCATION_SERVICE_URL}/api/admit-cards/verify/${qrToken}`)
}

export interface AllocationRunResult {
  allocatedCount: number
  unallocatedCandidateIds: number[]
}

export function runAllocation(): Promise<AllocationRunResult> {
  return request<AllocationRunResult>(`${ALLOCATION_SERVICE_URL}/api/allocation-runs`, { method: 'POST' })
}

export interface AdmitCard {
  id: number
  candidateId: number
  seatId: number
  version: number
  qrToken: string
  storageKey: string
  status: string
}

/** Urgent: e.g. the candidate's centre was cancelled, or their photo was updated. */
export function replaceAdmitCard(candidateId: number): Promise<AdmitCard> {
  return request<AdmitCard>(`${ALLOCATION_SERVICE_URL}/api/candidates/${candidateId}/admit-cards/replace`, {
    method: 'POST',
  })
}

export interface AnswerKeyEntry {
  questionId: string
  correctOption: string | null
  dropped: boolean
  multiCorrect: boolean
  acceptedOptions: string | null
}

export function publishAnswerKey(version: string, entries: AnswerKeyEntry[]): Promise<void> {
  return request<void>(`${SCORING_SERVICE_URL}/api/answer-keys/${version}`, {
    method: 'POST',
    body: JSON.stringify(entries),
  })
}

export interface ScoringRunResult {
  scoredCount: number
}

export function runScoring(version: string): Promise<ScoringRunResult> {
  return request<ScoringRunResult>(`${SCORING_SERVICE_URL}/api/scoring-runs/${version}`, { method: 'POST' })
}

export function schedulePublication(answerKeyVersion: string, scheduledAt: string): Promise<{ scheduleId: number }> {
  return request<{ scheduleId: number }>(`${SCORING_SERVICE_URL}/api/publication-schedules`, {
    method: 'POST',
    body: JSON.stringify({ answerKeyVersion, scheduledAt }),
  })
}

export function checkPublicationNow(): Promise<{ publishedCount: number }> {
  return request<{ publishedCount: number }>(`${SCORING_SERVICE_URL}/api/publication-schedules/check-now`, {
    method: 'POST',
  })
}

export function registerWebhook(departmentName: string, url: string, secret: string): Promise<{ subscriptionId: number }> {
  return request<{ subscriptionId: number }>(`${NOTIFY_SERVICE_URL}/api/webhooks`, {
    method: 'POST',
    body: JSON.stringify({ departmentName, url, secret }),
  })
}

export function triggerWebhook(eventType: string, payload: unknown): Promise<void> {
  return request<void>(`${NOTIFY_SERVICE_URL}/api/webhooks/trigger`, {
    method: 'POST',
    body: JSON.stringify({ eventType, payload }),
  })
}

export interface Notification {
  id: number
  candidateId: number
  channel: string
  message: string
  status: string
}

export function sendNotification(candidateId: number, message: string, idempotencyKey: string): Promise<Notification> {
  return request<Notification>(`${NOTIFY_SERVICE_URL}/api/notifications`, {
    method: 'POST',
    headers: { 'Idempotency-Key': idempotencyKey },
    body: JSON.stringify({ candidateId, message }),
  })
}

export type PublishedResult =
  | { status: 'NOT_PUBLISHED' }
  | { candidateId: number; answerKeyVersion: string; totalScore: number }

export function getPublishedResult(candidateId: number): Promise<PublishedResult> {
  return request<PublishedResult>(`${SCORING_SERVICE_URL}/api/results/${candidateId}`)
}
