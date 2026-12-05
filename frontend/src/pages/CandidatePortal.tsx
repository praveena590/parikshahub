import { useState } from 'react'
import {
  registerCandidate,
  payExamFee,
  fileObjection,
  verifyAdmitCard,
  type Candidate,
  type Payment,
  type Objection,
  type AdmitCardVerifyResult,
} from '../api/client'
import './CandidatePortal.css'

// Four independent steps a candidate goes through: register, pay the fee,
// optionally file an objection, and check an admit card's status. Each
// section keeps its own small bit of state - there's no shared form state
// to justify useReducer or a context here.
function CandidatePortal() {
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [phone, setPhone] = useState('')
  const [districtPreference, setDistrictPreference] = useState('')
  const [accessibilityNeeds, setAccessibilityNeeds] = useState(false)
  const [candidate, setCandidate] = useState<Candidate | null>(null)
  const [registerError, setRegisterError] = useState<string | null>(null)

  const [payment, setPayment] = useState<Payment | null>(null)
  const [paymentError, setPaymentError] = useState<string | null>(null)
  const [paying, setPaying] = useState(false)

  const [questionId, setQuestionId] = useState('')
  const [objectionReason, setObjectionReason] = useState('')
  const [objection, setObjection] = useState<Objection | null>(null)
  const [objectionError, setObjectionError] = useState<string | null>(null)

  const [qrToken, setQrToken] = useState('')
  const [verifyResult, setVerifyResult] = useState<AdmitCardVerifyResult | null>(null)
  const [verifyError, setVerifyError] = useState<string | null>(null)

  async function handleRegister(e: React.FormEvent) {
    e.preventDefault()
    setRegisterError(null)
    try {
      const saved = await registerCandidate({ fullName, email, phone, districtPreference, accessibilityNeeds })
      setCandidate(saved)
    } catch (err) {
      setRegisterError(err instanceof Error ? err.message : 'Registration failed')
    }
  }

  async function handlePay() {
    if (!candidate) return
    setPaymentError(null)
    setPaying(true)
    try {
      // A fresh key per click: the backend uses this to guarantee the ₹500
      // fee is never charged twice, even if this request is retried.
      const idempotencyKey = crypto.randomUUID()
      const result = await payExamFee(candidate.id, idempotencyKey)
      setPayment(result)
    } catch (err) {
      setPaymentError(err instanceof Error ? err.message : 'Payment failed')
    } finally {
      setPaying(false)
    }
  }

  async function handleFileObjection(e: React.FormEvent) {
    e.preventDefault()
    if (!candidate) return
    setObjectionError(null)
    try {
      const saved = await fileObjection(candidate.id, questionId, objectionReason)
      setObjection(saved)
    } catch (err) {
      setObjectionError(err instanceof Error ? err.message : 'Filing objection failed')
    }
  }

  async function handleVerify(e: React.FormEvent) {
    e.preventDefault()
    setVerifyError(null)
    try {
      const result = await verifyAdmitCard(qrToken)
      setVerifyResult(result)
    } catch (err) {
      setVerifyError(err instanceof Error ? err.message : 'Verification failed')
    }
  }

  return (
    <div className="candidate-portal">
      <h1>ParikshaHub Candidate Portal</h1>

      <section className="candidate-portal__card">
        <h2>1. Register</h2>
        {candidate ? (
          <p className="candidate-portal__success">
            Registered as candidate #{candidate.id} ({candidate.fullName})
          </p>
        ) : (
          <form onSubmit={handleRegister}>
            <label>
              Full name
              <input value={fullName} onChange={(e) => setFullName(e.target.value)} required />
            </label>
            <label>
              Email
              <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
            </label>
            <label>
              Phone
              <input value={phone} onChange={(e) => setPhone(e.target.value)} required />
            </label>
            <label>
              District preference
              <input
                value={districtPreference}
                onChange={(e) => setDistrictPreference(e.target.value)}
                placeholder="e.g. Patna"
                required
              />
            </label>
            <label className="candidate-portal__checkbox-label">
              <input
                type="checkbox"
                checked={accessibilityNeeds}
                onChange={(e) => setAccessibilityNeeds(e.target.checked)}
              />
              I need a ground-floor / scribe-accessible seat
            </label>
            <button type="submit">Register</button>
            {registerError && <p className="candidate-portal__error">{registerError}</p>}
          </form>
        )}
      </section>

      <section className="candidate-portal__card">
        <h2>2. Pay exam fee (₹500)</h2>
        {!candidate && <p className="candidate-portal__hint">Register first.</p>}
        {candidate && payment && (
          <p className="candidate-portal__success">
            Payment {payment.status.toLowerCase()} ({payment.newlyCreated ? 'just charged' : 'already paid earlier'})
          </p>
        )}
        {candidate && !payment && (
          <>
            <button onClick={handlePay} disabled={paying}>
              {paying ? 'Processing…' : 'Pay ₹500'}
            </button>
            {paymentError && <p className="candidate-portal__error">{paymentError}</p>}
          </>
        )}
      </section>

      <section className="candidate-portal__card">
        <h2>3. File an objection</h2>
        {!candidate && <p className="candidate-portal__hint">Register first.</p>}
        {candidate && (
          <form onSubmit={handleFileObjection}>
            <label>
              Question ID
              <input value={questionId} onChange={(e) => setQuestionId(e.target.value)} required />
            </label>
            <label>
              Reason
              <input value={objectionReason} onChange={(e) => setObjectionReason(e.target.value)} required />
            </label>
            <button type="submit">Submit objection</button>
            {objectionError && <p className="candidate-portal__error">{objectionError}</p>}
            {objection && (
              <p className="candidate-portal__success">
                Objection #{objection.id} filed - status: {objection.status}
              </p>
            )}
          </form>
        )}
      </section>

      <section className="candidate-portal__card">
        <h2>4. Check an admit card's status</h2>
        <form onSubmit={handleVerify}>
          <label>
            QR token
            <input value={qrToken} onChange={(e) => setQrToken(e.target.value)} required />
          </label>
          <button type="submit">Check status</button>
          {verifyError && <p className="candidate-portal__error">{verifyError}</p>}
          {verifyResult && <p className="candidate-portal__success">Status: {verifyResult.status}</p>}
        </form>
      </section>
    </div>
  )
}

export default CandidatePortal
