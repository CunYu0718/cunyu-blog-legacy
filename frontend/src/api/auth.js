import { request } from './http'

export function login(credentials) {
  return request('/api/auth/login', {
    method: 'POST',
    body: JSON.stringify(credentials)
  })
}

export function registerAccount(payload) {
  return request('/api/auth/register', {
    method: 'POST',
    body: JSON.stringify(payload)
  })
}

export function requestRegistrationEmailCode(email, website = '') {
  return request('/api/auth/registration/email-code', {
    method: 'POST',
    body: JSON.stringify({ email, website })
  })
}

export function fetchMe() {
  return request('/api/auth/me', {
    auth: true
  })
}

export function logout() {
  return request('/api/auth/logout', {
    method: 'POST',
    auth: true
  })
}

export function changePassword(payload) {
  return request('/api/auth/password', {
    method: 'POST',
    auth: true,
    body: JSON.stringify(payload)
  })
}

export function requestPasswordReset(email, website = '') {
  return request('/api/auth/password/forgot', {
    method: 'POST',
    body: JSON.stringify({ email, website })
  })
}

export function resetPassword(token, newPassword) {
  return request('/api/auth/password/reset', {
    method: 'POST',
    body: JSON.stringify({ token, newPassword })
  })
}

export function sendEmailVerification() {
  return request('/api/auth/email/verification', { method: 'POST', auth: true })
}

export function requestEmailVerification(email, website = '') {
  return request('/api/auth/email/verification/resend', {
    method: 'POST',
    body: JSON.stringify({ email, website })
  })
}

export function verifyEmail(token) {
  return request('/api/auth/email/verify', {
    method: 'POST',
    body: JSON.stringify({ token })
  })
}

export function listSessions() {
  return request('/api/auth/sessions', { auth: true })
}

export function revokeSession(id) {
  return request(`/api/auth/sessions/${id}`, { method: 'DELETE', auth: true })
}

export function setupTotp(password) {
  return request('/api/auth/totp/setup', {
    method: 'POST',
    auth: true,
    body: JSON.stringify({ password })
  })
}

export function enableTotp(code) {
  return request('/api/auth/totp/enable', {
    method: 'POST',
    auth: true,
    body: JSON.stringify({ code })
  })
}

export function disableTotp(password, code) {
  return request('/api/auth/totp', {
    method: 'DELETE',
    auth: true,
    body: JSON.stringify({ password, code })
  })
}
