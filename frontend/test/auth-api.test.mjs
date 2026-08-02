import assert from 'node:assert/strict'
import test from 'node:test'
import {
  requestPasswordReset,
  requestEmailVerification,
  requestRegistrationEmailCode,
  resetPassword,
  sendEmailVerification,
  setupTotp,
  verifyEmail
} from '../src/api/auth.js'
import { confirmNewsletter, subscribeToNewsletter, unsubscribeNewsletter } from '../src/api/subscriptions.js'
import { request } from '../src/api/http.js'
import { getSiteCapabilities } from '../src/api/site.js'
import {
  authState,
  canWrite,
  clearSession,
  isAdmin,
  isAuthenticated,
  isStaff,
  refreshUser,
  setSession
} from '../src/stores/auth.js'

function mockResponse(status = 204, content = '') {
  return {
    ok: status >= 200 && status < 300,
    status,
    headers: { get: () => null },
    text: async () => content
  }
}

test('password recovery requests use generic public endpoints', async () => {
  const calls = []
  globalThis.fetch = async (url, options) => {
    calls.push({ url, options })
    return mockResponse(202)
  }

  await requestPasswordReset('reader@example.com')

  assert.equal(calls[0].url, '/api/auth/password/forgot')
  assert.equal(calls[0].options.method, 'POST')
  assert.deepEqual(JSON.parse(calls[0].options.body), {
    email: 'reader@example.com',
    website: ''
  })
})

test('reset and email verification tokens stay in request bodies', async () => {
  const calls = []
  globalThis.fetch = async (url, options) => {
    calls.push({ url, options })
    return mockResponse(204)
  }

  await resetPassword('reset-token', 'strong-password-2026')
  await verifyEmail('verify-token')

  assert.equal(calls[0].url, '/api/auth/password/reset')
  assert.deepEqual(JSON.parse(calls[0].options.body), {
    token: 'reset-token',
    newPassword: 'strong-password-2026'
  })
  assert.equal(calls[1].url, '/api/auth/email/verify')
  assert.deepEqual(JSON.parse(calls[1].options.body), { token: 'verify-token' })
})

test('sensitive account actions use same-origin authenticated requests', async () => {
  const calls = []
  globalThis.fetch = async (url, options) => {
    calls.push({ url, options })
    return mockResponse(204)
  }

  await sendEmailVerification()
  await setupTotp('current-password')

  assert.equal(calls[0].url, '/api/auth/email/verification')
  assert.equal(calls[0].options.credentials, 'same-origin')
  assert.equal(calls[1].url, '/api/auth/totp/setup')
  assert.deepEqual(JSON.parse(calls[1].options.body), { password: 'current-password' })
})

test('email verification can be resent without exposing account existence', async () => {
  const calls = []
  globalThis.fetch = async (url, options) => {
    calls.push({ url, options })
    return mockResponse(202)
  }

  await requestEmailVerification('reader@example.com')

  assert.equal(calls[0].url, '/api/auth/email/verification/resend')
  assert.deepEqual(JSON.parse(calls[0].options.body), {
    email: 'reader@example.com', website: ''
  })
})

test('registration requests a numeric code through a dedicated endpoint', async () => {
  const calls = []
  globalThis.fetch = async (url, options) => {
    calls.push({ url, options })
    return mockResponse(202)
  }

  await requestRegistrationEmailCode('reader@example.com')

  assert.equal(calls[0].url, '/api/auth/registration/email-code')
  assert.deepEqual(JSON.parse(calls[0].options.body), {
    email: 'reader@example.com', website: ''
  })
})

test('newsletter subscription uses consent and body tokens', async () => {
  const calls = []
  globalThis.fetch = async (url, options) => {
    calls.push({ url, options })
    return mockResponse(options.method === 'POST' && url === '/api/subscriptions' ? 202 : 204)
  }

  await subscribeToNewsletter('reader@example.com')
  await confirmNewsletter('confirm-token')
  await unsubscribeNewsletter('unsubscribe-token')

  assert.deepEqual(JSON.parse(calls[0].options.body), {
    email: 'reader@example.com', acceptedPrivacy: true, website: ''
  })
  assert.deepEqual(JSON.parse(calls[1].options.body), { token: 'confirm-token' })
  assert.deepEqual(JSON.parse(calls[2].options.body), { token: 'unsubscribe-token' })
})

test('site capabilities are cached for consistent feature rendering', async () => {
  let calls = 0
  globalThis.fetch = async () => {
    calls += 1
    return mockResponse(200, JSON.stringify({
      accountEmailEnabled: false,
      newsletterEnabled: false,
      commentNotificationsEnabled: false
    }))
  }

  const first = await getSiteCapabilities()
  const second = await getSiteCapabilities()

  assert.equal(calls, 1)
  assert.deepEqual(first, second)
})

test('requests fail with a readable timeout message', async () => {
  globalThis.fetch = async (url, options) => new Promise((resolve, reject) => {
    options.signal.addEventListener('abort', () => {
      const error = new Error('aborted')
      error.name = 'AbortError'
      reject(error)
    })
  })

  await assert.rejects(request('/api/slow', { timeoutMs: 1 }), /请求超时/)
})

test('network failures and unauthorized responses are safe and readable', async () => {
  globalThis.fetch = async () => { throw new TypeError('connection reset') }
  await assert.rejects(request('/api/offline'), /网络连接失败/)

  setSession({
    user: { id: 1, username: 'admin', displayName: '管理员', role: 'ADMIN' },
    expiresAt: '2999-01-01T00:00:00Z'
  })
  globalThis.fetch = async () => ({
    ok: false,
    status: 401,
    headers: { get: () => 'application/json' },
    json: async () => ({ message: '登录状态已失效' })
  })
  await assert.rejects(request('/api/private'), /登录状态已失效/)
  assert.equal(authState.user, null)
})

test('form uploads do not override the browser multipart boundary', async () => {
  let requestOptions
  globalThis.fetch = async (_url, options) => {
    requestOptions = options
    return mockResponse(204)
  }
  const formData = new FormData()
  formData.append('file', new Blob(['cover']), 'cover.txt')
  await request('/api/uploads/covers', { method: 'POST', body: formData })

  assert.equal(requestOptions.headers['Content-Type'], undefined)
  assert.equal(requestOptions.credentials, 'same-origin')
})

test('expired or malformed sessions never grant staff capabilities', () => {
  const admin = { id: 1, username: 'admin', displayName: '管理员', role: 'ADMIN' }
  setSession({ user: admin, expiresAt: '2000-01-01T00:00:00Z' })
  assert.equal(isAuthenticated.value, false)
  assert.equal(isAdmin.value, false)
  assert.equal(canWrite.value, false)
  assert.equal(isStaff.value, false)

  setSession({ user: admin, expiresAt: 'not-a-date' })
  assert.equal(isAuthenticated.value, false)
  assert.equal(isAdmin.value, false)
  clearSession()
})

test('only administrators receive article authoring capabilities', () => {
  setSession({
    user: { id: 2, username: 'legacy-editor', displayName: '历史编辑', role: 'EDITOR' },
    expiresAt: '2999-01-01T00:00:00Z'
  })
  assert.equal(isStaff.value, true)
  assert.equal(canWrite.value, false)

  setSession({
    user: { id: 1, username: 'admin', displayName: '管理员', role: 'ADMIN' },
    expiresAt: '2999-01-01T00:00:00Z'
  })
  assert.equal(canWrite.value, true)
  clearSession()
})

test('a successful server refresh discards a stale client expiry', () => {
  const user = { id: 7, username: 'reader', displayName: '读者', role: 'USER' }
  setSession({ user, expiresAt: '2000-01-01T00:00:00Z' })
  assert.equal(isAuthenticated.value, false)

  refreshUser(user)
  assert.equal(authState.expiresAt, '')
  assert.equal(isAuthenticated.value, true)
  clearSession()
})

test('sessions remain usable when browser storage is unavailable', () => {
  setSession({
    user: { id: 7, username: 'reader', displayName: '读者', role: 'USER' },
    expiresAt: '2999-01-01T00:00:00'
  })

  assert.equal(authState.user.username, 'reader')
  clearSession()
  assert.equal(authState.user, null)
})
