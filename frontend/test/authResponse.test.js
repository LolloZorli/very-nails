import assert from 'node:assert/strict'
import test from 'node:test'
import { parseAuthResponse } from '../src/authResponse.js'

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
