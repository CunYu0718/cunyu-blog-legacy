import { request } from './http'

export function listUsers(filters = {}) {
  const params = new URLSearchParams()
  Object.entries(filters).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') {
      params.set(key, value)
    }
  })
  const query = params.toString()
  return request(query ? `/api/users?${query}` : '/api/users', {
    auth: true
  })
}

export function createUser(user) {
  return request('/api/users', {
    method: 'POST',
    auth: true,
    body: JSON.stringify(user)
  })
}

export function updateUser(id, user) {
  return request(`/api/users/${id}`, {
    method: 'PUT',
    auth: true,
    body: JSON.stringify(user)
  })
}

export function deleteUser(id) {
  return request(`/api/users/${id}`, {
    method: 'DELETE',
    auth: true
  })
}
