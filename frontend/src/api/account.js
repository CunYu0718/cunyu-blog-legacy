import { request } from './http'

export function updateProfile(payload) {
  return request('/api/account/profile', {
    method: 'PUT',
    auth: true,
    body: JSON.stringify(payload)
  })
}

export function listBookmarks(page = 0, size = 12) {
  return request(`/api/account/bookmarks?page=${page}&size=${size}`, { auth: true })
}

export function getAccountExport() {
  return request('/api/account/export', { auth: true })
}

export function deleteAccount(password) {
  return request('/api/account', {
    method: 'DELETE',
    auth: true,
    body: JSON.stringify({ password })
  })
}
