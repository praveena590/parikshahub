import { useState } from 'react'
import { registerWebhook, getPublishedResult, type PublishedResult } from '../api/client'
import './DepartmentPortal.css'

/**
 * Recomputes the same hex-encoded HMAC-SHA256 the backend's WebhookSigner
 * produces (see notify-service), using the browser's built-in Web Crypto
 * API - no crypto library dependency needed.
 */
async function computeHmacSha256Hex(secret: string, payload: string): Promise<string> {
  const encoder = new TextEncoder()
  const key = await crypto.subtle.importKey('raw', encoder.encode(secret), { name: 'HMAC', hash: 'SHA-256' }, false, [
    'sign',
  ])
  const signatureBuffer = await crypto.subtle.sign('HMAC', key, encoder.encode(payload))
  return Array.from(new Uint8Array(signatureBuffer))
    .map((byte) => byte.toString(16).padStart(2, '0'))
    .join('')
}

// Three independent department-facing actions: register where we want
// webhooks delivered, verify a received delivery's signature ourselves
// (without needing backend access), and look up a candidate's result.
function DepartmentPortal() {
  const [departmentName, setDepartmentName] = useState('')
  const [webhookUrl, setWebhookUrl] = useState('')
  const [webhookSecret, setWebhookSecret] = useState('')
  const [registerMessage, setRegisterMessage] = useState<string | null>(null)
  const [registerError, setRegisterError] = useState<string | null>(null)

  const [verifyPayload, setVerifyPayload] = useState('')
  const [verifySignature, setVerifySignature] = useState('')
  const [verifySecret, setVerifySecret] = useState('')
  const [verifyResult, setVerifyResult] = useState<'MATCH' | 'MISMATCH' | null>(null)
  const [verifyError, setVerifyError] = useState<string | null>(null)

  const [resultCandidateId, setResultCandidateId] = useState('')
  const [result, setResult] = useState<PublishedResult | null>(null)
  const [resultError, setResultError] = useState<string | null>(null)

  async function handleRegister(e: React.FormEvent) {
    e.preventDefault()
    setRegisterError(null)
    setRegisterMessage(null)
    try {
      const response = await registerWebhook(departmentName, webhookUrl, webhookSecret)
      setRegisterMessage(`Registered (subscription #${response.subscriptionId}). Keep the secret - you'll need it to verify deliveries.`)
    } catch (err) {
      setRegisterError(err instanceof Error ? err.message : 'Registration failed')
    }
  }

  async function handleVerifySignature(e: React.FormEvent) {
    e.preventDefault()
    setVerifyError(null)
    setVerifyResult(null)
    try {
      const computed = await computeHmacSha256Hex(verifySecret, verifyPayload)
      // The delivery's X-Signature header looks like "sha256=<hex>" - accept
      // it with or without that prefix.
      const provided = verifySignature.replace(/^sha256=/, '').trim()
      setVerifyResult(computed === provided ? 'MATCH' : 'MISMATCH')
    } catch (err) {
      setVerifyError(err instanceof Error ? err.message : 'Could not compute signature')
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
    <div className="department-portal">
      <h1>Department Portal</h1>

      <section className="department-portal__card">
        <h2>Register your webhook endpoint</h2>
        <form onSubmit={handleRegister}>
          <label>
            Department name
            <input value={departmentName} onChange={(e) => setDepartmentName(e.target.value)} required />
          </label>
          <label>
            Your endpoint URL
            <input value={webhookUrl} onChange={(e) => setWebhookUrl(e.target.value)} required />
          </label>
          <label>
            Shared secret (you choose this - keep it safe)
            <input value={webhookSecret} onChange={(e) => setWebhookSecret(e.target.value)} required />
          </label>
          <button type="submit">Register</button>
        </form>
        {registerError && <p className="department-portal__error">{registerError}</p>}
        {registerMessage && <p className="department-portal__success">{registerMessage}</p>}
      </section>

      <section className="department-portal__card">
        <h2>Verify a webhook delivery's signature</h2>
        <p className="department-portal__hint">
          Paste the exact request body you received, its X-Signature header, and your shared secret - this checks it
          entirely in your browser, nothing is sent anywhere.
        </p>
        <form onSubmit={handleVerifySignature}>
          <label>
            Payload (exact request body)
            <textarea
              className="department-portal__textarea"
              value={verifyPayload}
              onChange={(e) => setVerifyPayload(e.target.value)}
              rows={4}
              required
            />
          </label>
          <label>
            X-Signature header value
            <input value={verifySignature} onChange={(e) => setVerifySignature(e.target.value)} required />
          </label>
          <label>
            Your shared secret
            <input value={verifySecret} onChange={(e) => setVerifySecret(e.target.value)} required />
          </label>
          <button type="submit">Verify</button>
        </form>
        {verifyError && <p className="department-portal__error">{verifyError}</p>}
        {verifyResult === 'MATCH' && <p className="department-portal__success">Signature matches - this delivery is genuine.</p>}
        {verifyResult === 'MISMATCH' && (
          <p className="department-portal__error">Signature does not match - do not trust this payload.</p>
        )}
      </section>

      <section className="department-portal__card">
        <h2>Check a candidate's result</h2>
        <form onSubmit={handleCheckResult}>
          <label>
            Candidate ID
            <input value={resultCandidateId} onChange={(e) => setResultCandidateId(e.target.value)} required />
          </label>
          <button type="submit">Check</button>
        </form>
        {resultError && <p className="department-portal__error">{resultError}</p>}
        {result && 'totalScore' in result && (
          <p className="department-portal__success">
            Score: {result.totalScore} (answer key {result.answerKeyVersion})
          </p>
        )}
        {result && !('totalScore' in result) && <p className="department-portal__hint">Not published yet.</p>}
      </section>
    </div>
  )
}

export default DepartmentPortal
