import { useState } from 'react'
import {
  getCandidate,
  resolveObjection,
  replaceAdmitCard,
  sendNotification,
  getPublishedResult,
  type Candidate,
  type ObjectionResolution,
  type AdmitCard,
  type Notification,
  type PublishedResult,
} from '../api/client'
import './HelpdeskPage.css'

// Five independent support-desk actions a helpdesk agent might take for a
// candidate who calls in - each is its own card with its own small bit of
// state, same pattern as AdminDashboard.
function HelpdeskPage() {
  const [lookupId, setLookupId] = useState('')
  const [candidate, setCandidate] = useState<Candidate | null>(null)
  const [lookupError, setLookupError] = useState<string | null>(null)

  const [objectionId, setObjectionId] = useState('')
  const [upheld, setUpheld] = useState(true)
  const [resolution, setResolution] = useState<ObjectionResolution | null>(null)
  const [resolveError, setResolveError] = useState<string | null>(null)

  const [replaceCandidateId, setReplaceCandidateId] = useState('')
  const [replacedCard, setReplacedCard] = useState<AdmitCard | null>(null)
  const [replaceError, setReplaceError] = useState<string | null>(null)

  const [notifyCandidateId, setNotifyCandidateId] = useState('')
  const [notifyMessage, setNotifyMessage] = useState('')
  const [notification, setNotification] = useState<Notification | null>(null)
  const [notifyError, setNotifyError] = useState<string | null>(null)

  const [resultCandidateId, setResultCandidateId] = useState('')
  const [result, setResult] = useState<PublishedResult | null>(null)
  const [resultError, setResultError] = useState<string | null>(null)

  async function handleLookup(e: React.FormEvent) {
    e.preventDefault()
    setLookupError(null)
    try {
      setCandidate(await getCandidate(Number(lookupId)))
    } catch (err) {
      setLookupError(err instanceof Error ? err.message : 'Lookup failed')
    }
  }

  async function handleResolveObjection(e: React.FormEvent) {
    e.preventDefault()
    setResolveError(null)
    try {
      // A fresh key per click: resolving the same objection twice must never
      // refund the candidate twice, which is exactly what this key guards.
      const idempotencyKey = crypto.randomUUID()
      setResolution(await resolveObjection(Number(objectionId), upheld, idempotencyKey))
    } catch (err) {
      setResolveError(err instanceof Error ? err.message : 'Resolving objection failed')
    }
  }

  async function handleReplaceAdmitCard(e: React.FormEvent) {
    e.preventDefault()
    setReplaceError(null)
    try {
      setReplacedCard(await replaceAdmitCard(Number(replaceCandidateId)))
    } catch (err) {
      setReplaceError(err instanceof Error ? err.message : 'Replacing admit card failed')
    }
  }

  async function handleSendNotification(e: React.FormEvent) {
    e.preventDefault()
    setNotifyError(null)
    try {
      const idempotencyKey = crypto.randomUUID()
      setNotification(await sendNotification(Number(notifyCandidateId), notifyMessage, idempotencyKey))
    } catch (err) {
      setNotifyError(err instanceof Error ? err.message : 'Sending notification failed')
    }
  }

  async function handleCheckResult(e: React.FormEvent) {
    e.preventDefault()
    setResultError(null)
    try {
      setResult(await getPublishedResult(Number(resultCandidateId)))
    } catch (err) {
      setResultError(err instanceof Error ? err.message : 'Checking result failed')
    }
  }

  return (
    <div className="helpdesk-page">
      <h1>Helpdesk</h1>

      <section className="helpdesk-page__card">
        <h2>Look up a candidate</h2>
        <form onSubmit={handleLookup}>
          <label>
            Candidate ID
            <input value={lookupId} onChange={(e) => setLookupId(e.target.value)} required />
          </label>
          <button type="submit">Look up</button>
        </form>
        {lookupError && <p className="helpdesk-page__error">{lookupError}</p>}
        {candidate && (
          <p className="helpdesk-page__success">
            {candidate.fullName} · {candidate.email} · {candidate.phone} · district: {candidate.districtPreference}
            {candidate.accessibilityNeeds && ' · needs accessible seat'}
          </p>
        )}
      </section>

      <section className="helpdesk-page__card">
        <h2>Resolve an objection</h2>
        <form onSubmit={handleResolveObjection}>
          <label>
            Objection ID
            <input value={objectionId} onChange={(e) => setObjectionId(e.target.value)} required />
          </label>
          <label className="helpdesk-page__radio-label">
            <input type="radio" checked={upheld} onChange={() => setUpheld(true)} />
            Upheld (refund ₹100)
          </label>
          <label className="helpdesk-page__radio-label">
            <input type="radio" checked={!upheld} onChange={() => setUpheld(false)} />
            Rejected
          </label>
          <button type="submit">Resolve</button>
        </form>
        {resolveError && <p className="helpdesk-page__error">{resolveError}</p>}
        {resolution && (
          <p className="helpdesk-page__success">
            Objection #{resolution.objection.id} is now {resolution.objection.status}
            {resolution.refund && ` - refund #${resolution.refund.id} (${resolution.refund.status})`}
          </p>
        )}
      </section>

      <section className="helpdesk-page__card">
        <h2>Replace an admit card (urgent)</h2>
        <p className="helpdesk-page__hint">Use this after a photo update or a centre cancellation.</p>
        <form onSubmit={handleReplaceAdmitCard}>
          <label>
            Candidate ID
            <input value={replaceCandidateId} onChange={(e) => setReplaceCandidateId(e.target.value)} required />
          </label>
          <button type="submit">Replace admit card</button>
        </form>
        {replaceError && <p className="helpdesk-page__error">{replaceError}</p>}
        {replacedCard && (
          <p className="helpdesk-page__success">
            Old admit card invalidated; v{replacedCard.version + 1} is being generated now.
          </p>
        )}
      </section>

      <section className="helpdesk-page__card">
        <h2>Resend a notification</h2>
        <form onSubmit={handleSendNotification}>
          <label>
            Candidate ID
            <input value={notifyCandidateId} onChange={(e) => setNotifyCandidateId(e.target.value)} required />
          </label>
          <label>
            Message
            <input value={notifyMessage} onChange={(e) => setNotifyMessage(e.target.value)} required />
          </label>
          <button type="submit">Send</button>
        </form>
        {notifyError && <p className="helpdesk-page__error">{notifyError}</p>}
        {notification && (
          <p className="helpdesk-page__success">
            Notification {notification.status.toLowerCase()} via {notification.channel}
          </p>
        )}
      </section>

      <section className="helpdesk-page__card">
        <h2>Check a candidate's result</h2>
        <form onSubmit={handleCheckResult}>
          <label>
            Candidate ID
            <input value={resultCandidateId} onChange={(e) => setResultCandidateId(e.target.value)} required />
          </label>
          <button type="submit">Check</button>
        </form>
        {resultError && <p className="helpdesk-page__error">{resultError}</p>}
        {result && 'totalScore' in result && (
          <p className="helpdesk-page__success">
            Score: {result.totalScore} (answer key {result.answerKeyVersion})
          </p>
        )}
        {result && !('totalScore' in result) && <p className="helpdesk-page__hint">Not published yet.</p>}
      </section>
    </div>
  )
}

export default HelpdeskPage
