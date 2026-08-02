import { request } from './http'

export function listPostComments(postId, filters = {}) {
  const params = new URLSearchParams()
  Object.entries(filters).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') {
      params.set(key, value)
    }
  })
  const query = params.toString()
  return request(query ? `/api/posts/${postId}/comments?${query}` : `/api/posts/${postId}/comments`)
}

export function createPostComment(postId, comment) {
  return request(`/api/posts/${postId}/comments`, {
    method: 'POST',
    body: JSON.stringify(comment)
  })
}

export function listAdminComments(filters = {}) {
  const params = new URLSearchParams()
  Object.entries(filters).forEach(([key, value]) => {
    if (value) {
      params.set(key, value)
    }
  })
  const query = params.toString()
  return request(query ? `/api/admin/comments?${query}` : '/api/admin/comments', {
    auth: true
  })
}

export function reviewComment(id, status) {
  return request(`/api/admin/comments/${id}`, {
    method: 'PUT',
    auth: true,
    body: JSON.stringify({ status })
  })
}

export function setCommentPinned(id, pinned) {
  return request(`/api/admin/comments/${id}/pin?value=${pinned}`, {
    method: 'POST',
    auth: true
  })
}

export function deleteComment(id) {
  return request(`/api/admin/comments/${id}`, {
    method: 'DELETE',
    auth: true
  })
}
