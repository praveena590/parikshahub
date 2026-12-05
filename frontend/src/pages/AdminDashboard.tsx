import { useState } from 'react'
import {
  runAllocation,
  publishAnswerKey,
  runScoring,
  schedulePublication,
  checkPublicationNow,
  registerWebhook,
  triggerWebhook,
  type AllocationRunResult,
  type ScoringRunResult,
} from '../api/client'
import './AdminDashboard.css'

// Five independent admin actions, each its own card with its own small bit
// of state - this is a control panel, not a single form, so there's no
// shared state to lift up or a reducer to justify.
function AdminDashboard() {
  const [allocationResult, setAllocationResult] = useState<AllocationRunResult | null>(null)
  const [allocationError, setAllocationError] = useState<string | null>(null)
  const [allocating, setAllocating] = useState(false)

  const [answerKeyVersion, setAnswerKeyVersion] = useState('v1')
  const [answerKeyJson, setAnswerKeyJson] = useState(
    '[\n  { "questionId": "Q1", "correctOption": "A", "dropped": false, "multiCorrect": false, "acceptedOptions": null }\n]',
  )
  const [answerKeyMessage, setAnswerKeyMessage] = useState<string | null>(null)
  const [answerKeyError, setAnswerKeyError] = useState<string | null>(null)

  const [scoringVersion, setScoringVersion] = useState('v1')
  const [scoringResult, setScoringResult] = useState<ScoringRunResult | null>(null)
  const [scoringError, setScoringError] = useState<string | null>(null)

  const [publishVersion, setPublishVersion] = useState('v1')
  const [scheduledAt, setScheduledAt] = useState('')
  const [scheduleMessage, setScheduleMessage] = useState<string | null>(null)
  const [scheduleError, setScheduleError] = useState<string | null>(null)

  const [departmentName, setDepartmentName] = useState('')
  const [webhookUrl, setWebhookUrl] = useState('')
  const [webhookSecret, setWebhookSecret] = useState('')
  const [webhookMessage, setWebhookMessage] = useState<string | null>(null)
  const [webhookError, setWebhookError] = useState<string | null>(null)

  async function handleRunAllocation() {
    setAllocationError(null)
    setAllocating(true)
    try {
      setAllocationResult(await runAllocation())
    } catch (err) {
      setAllocationError(err instanceof Error ? err.message : 'Allocation run failed')
    } finally {
      setAllocating(false)
    }
  }

  async function handlePublishAnswerKey(e: React.FormEvent) {
    e.preventDefault()
    setAnswerKeyError(null)
    setAnswerKeyMessage(null)
    try {
      const entries = JSON.parse(answerKeyJson)
      await publishAnswerKey(answerKeyVersion, entries)
      setAnswerKeyMessage(`Answer key ${answerKeyVersion} published.`)
    } catch (err) {
      setAnswerKeyError(err instanceof Error ? err.message : 'Publishing answer key failed')
    }
  }

  async function handleRunScoring(e: React.FormEvent) {
    e.preventDefault()
    setScoringError(null)
    try {
      setScoringResult(await runScoring(scoringVersion))
    } catch (err) {
      setScoringError(err instanceof Error ? err.message : 'Scoring run failed')
    }
  }

  async function handleSchedulePublication(e: React.FormEvent) {
    e.preventDefault()
    setScheduleError(null)
    setScheduleMessage(null)
    try {
      // The <input type="datetime-local"> value has no timezone - treat it
      // as the browser's local time and convert to the ISO instant the
      // backend expects.
      const scheduledAtIso = new Date(scheduledAt).toISOString()
      const result = await schedulePublication(publishVersion, scheduledAtIso)
      setScheduleMessage(`Scheduled (schedule #${result.scheduleId}).`)
    } catch (err) {
      setScheduleError(err instanceof Error ? err.message : 'Scheduling publication failed')
    }
  }

  async function handleCheckNow() {
    setScheduleError(null)
    try {
      const result = await checkPublicationNow()
      setScheduleMessage(`Check ran - published ${result.publishedCount} candidate(s).`)
    } catch (err) {
      setScheduleError(err instanceof Error ? err.message : 'Publication check failed')
    }
  }

  async function handleRegisterWebhook(e: React.FormEvent) {
    e.preventDefault()
    setWebhookError(null)
    setWebhookMessage(null)
    try {
      const result = await registerWebhook(departmentName, webhookUrl, webhookSecret)
      setWebhookMessage(`Registered (subscription #${result.subscriptionId}).`)
    } catch (err) {
      setWebhookError(err instanceof Error ? err.message : 'Registering webhook failed')
    }
  }

  async function handleTriggerWebhook() {
    setWebhookError(null)
    try {
      await triggerWebhook('TEST_EVENT', { message: 'Hello from the admin dashboard' })
      setWebhookMessage('Test webhook triggered - check each subscription URL for delivery.')
    } catch (err) {
      setWebhookError(err instanceof Error ? err.message : 'Triggering webhook failed')
    }
  }

  return (
    <div className="admin-dashboard">
      <h1>Admin Dashboard</h1>

      <section className="admin-dashboard__card">
        <h2>Seat allocation</h2>
        <button onClick={handleRunAllocation} disabled={allocating}>
          {allocating ? 'Running…' : 'Run allocation'}
        </button>
        {allocationError && <p className="admin-dashboard__error">{allocationError}</p>}
        {allocationResult && (
          <p className="admin-dashboard__success">
            Allocated {allocationResult.allocatedCount} candidate(s); {allocationResult.unallocatedCandidateIds.length}{' '}
            left unallocated.
          </p>
        )}
      </section>

      <section className="admin-dashboard__card">
        <h2>Answer key</h2>
        <form onSubmit={handlePublishAnswerKey}>
          <label>
            Version
            <select value={answerKeyVersion} onChange={(e) => setAnswerKeyVersion(e.target.value)}>
              <option value="v1">v1 (provisional)</option>
              <option value="v2">v2 (revised)</option>
            </select>
          </label>
          <label>
            Entries (JSON array)
            <textarea
              className="admin-dashboard__textarea"
              value={answerKeyJson}
              onChange={(e) => setAnswerKeyJson(e.target.value)}
              rows={6}
            />
          </label>
          <button type="submit">Publish</button>
          {answerKeyError && <p className="admin-dashboard__error">{answerKeyError}</p>}
          {answerKeyMessage && <p className="admin-dashboard__success">{answerKeyMessage}</p>}
        </form>
      </section>

      <section className="admin-dashboard__card">
        <h2>Scoring</h2>
        <form onSubmit={handleRunScoring}>
          <label>
            Version
            <select value={scoringVersion} onChange={(e) => setScoringVersion(e.target.value)}>
              <option value="v1">v1</option>
              <option value="v2">v2</option>
            </select>
          </label>
          <button type="submit">Run scoring</button>
          {scoringError && <p className="admin-dashboard__error">{scoringError}</p>}
          {scoringResult && (
            <p className="admin-dashboard__success">Scored {scoringResult.scoredCount} candidate(s).</p>
          )}
        </form>
      </section>

      <section className="admin-dashboard__card">
        <h2>Result publication</h2>
        <form onSubmit={handleSchedulePublication}>
          <label>
            Version
            <select value={publishVersion} onChange={(e) => setPublishVersion(e.target.value)}>
              <option value="v1">v1</option>
              <option value="v2">v2</option>
            </select>
          </label>
          <label>
            Scheduled at
            <input type="datetime-local" value={scheduledAt} onChange={(e) => setScheduledAt(e.target.value)} required />
          </label>
          <button type="submit">Schedule</button>
        </form>
        <button onClick={handleCheckNow}>Check now</button>
        {scheduleError && <p className="admin-dashboard__error">{scheduleError}</p>}
        {scheduleMessage && <p className="admin-dashboard__success">{scheduleMessage}</p>}
      </section>

      <section className="admin-dashboard__card">
        <h2>Department webhooks</h2>
        <form onSubmit={handleRegisterWebhook}>
          <label>
            Department name
            <input value={departmentName} onChange={(e) => setDepartmentName(e.target.value)} required />
          </label>
          <label>
            URL
            <input value={webhookUrl} onChange={(e) => setWebhookUrl(e.target.value)} required />
          </label>
          <label>
            Shared secret
            <input value={webhookSecret} onChange={(e) => setWebhookSecret(e.target.value)} required />
          </label>
          <button type="submit">Register</button>
        </form>
        <button onClick={handleTriggerWebhook}>Trigger test webhook</button>
        {webhookError && <p className="admin-dashboard__error">{webhookError}</p>}
        {webhookMessage && <p className="admin-dashboard__success">{webhookMessage}</p>}
      </section>
    </div>
  )
}

export default AdminDashboard
