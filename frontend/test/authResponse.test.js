import assert from 'node:assert/strict'
import test from 'node:test'
import { parseAuthResponse } from '../src/authResponse.js'
import { canUseFreeTreatment } from '../src/userBenefits.js'

const user = { id: 1, name: 'Veronica', role: 'CLIENT' }

test('accepts a complete authentication response', () => {
  const result = parseAuthResponse({ token: 'signed-token', user })

  assert.deepEqual(result, { token: 'signed-token', user })
})

test('accepts the admin role', () => {
  assert.equal(parseAuthResponse({ token: 'signed-token', user: { role: 'ADMIN' } }).user.role, 'ADMIN')
})

test('rejects a response without a user before it reaches app state', () => {
  assert.throws(() => parseAuthResponse({ token: 'signed-token' }), /Risposta di accesso non valida/)
})

test('rejects missing credentials or an invalid user role', () => {
  for (const payload of [
    { user },
    { token: '', user },
    { token: 'signed-token', user: {} },
    { token: 'signed-token', user: { role: 'UNKNOWN' } },
    null,
  ]) {
    assert.throws(() => parseAuthResponse(payload), /Risposta di accesso non valida/)
  }
})

test('uses server fidelity eligibility and supports older backend responses', () => {
  assert.equal(canUseFreeTreatment({ stamps: 5, goal: 5, freeEligible: false }), false)
  assert.equal(canUseFreeTreatment({ stamps: 5, goal: 5, freeEligible: true }), true)
  assert.equal(canUseFreeTreatment({ stamps: 5, goal: 5 }), true)
  assert.equal(canUseFreeTreatment({ stamps: 4, goal: 5 }), false)
})
