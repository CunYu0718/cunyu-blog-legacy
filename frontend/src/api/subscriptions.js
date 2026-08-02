import { request } from './http'

export function subscribeToNewsletter(email) {
  return request('/api/subscriptions', {
    method: 'POST',
    body: JSON.stringify({ email, acceptedPrivacy: true, website: '' })
  })
}

export function confirmNewsletter(token) {
  return request('/api/subscriptions/confirm', {
    method: 'POST',
    body: JSON.stringify({ token })
  })
}

export function unsubscribeNewsletter(token) {
  return request('/api/subscriptions/unsubscribe', {
    method: 'POST',
    body: JSON.stringify({ token })
  })
}
