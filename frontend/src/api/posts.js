import { request } from './http'

export function listPosts(filters = {}) {
  const params = new URLSearchParams()
  Object.entries(filters).forEach(([key, value]) => {
    if (value) {
      params.set(key, value)
    }
  })
  const query = params.toString()
  return request(query ? `/api/posts?${query}` : '/api/posts')
}

export function listFeaturedPosts() {
  return request('/api/posts/featured')
}

export function listCategories() {
  return request('/api/posts/categories')
}

export function listTags() {
  return request('/api/posts/tags')
}

export function listArchivePeriods() {
  return request('/api/posts/archives')
}

export function listArchivePosts(year, month, filters = {}) {
  const params = new URLSearchParams({
    page: String(filters.page ?? 0),
    size: String(filters.size ?? 10)
  })
  return request(`/api/posts/archives/${year}/${month}?${params}`)
}

export function listAuthorPosts(name, filters = {}) {
  const params = new URLSearchParams({
    page: String(filters.page ?? 0),
    size: String(filters.size ?? 12)
  })
  return request(`/api/posts/authors/${encodeURIComponent(name)}?${params}`)
}

export function getPostStats() {
  return request('/api/posts/stats')
}

export function getPost(id, options = {}) {
  const params = new URLSearchParams()
  if (options.track === false) {
    params.set('track', 'false')
  }
  const query = params.toString()
  return request(query ? `/api/posts/${id}?${query}` : `/api/posts/${id}`)
}

export function getPostEngagement(id) {
  return request(`/api/posts/${id}/engagement`)
}

export function setPostLiked(id, liked) {
  return request(`/api/posts/${id}/like`, {
    method: liked ? 'POST' : 'DELETE',
    auth: true
  })
}

export function setPostBookmarked(id, bookmarked) {
  return request(`/api/posts/${id}/bookmark`, {
    method: bookmarked ? 'POST' : 'DELETE',
    auth: true
  })
}

export function listAdminPosts(filters = {}) {
  const params = new URLSearchParams()
  Object.entries(filters).forEach(([key, value]) => {
    if (value) {
      params.set(key, value)
    }
  })
  const query = params.toString()
  return request(query ? `/api/admin/posts?${query}` : '/api/admin/posts', { auth: true })
}

export function getAdminPost(id) {
  return request(`/api/admin/posts/${id}`, { auth: true })
}

export function createPost(post) {
  return request('/api/admin/posts', {
    method: 'POST',
    auth: true,
    body: JSON.stringify(post)
  })
}

export function updatePost(id, post) {
  return request(`/api/admin/posts/${id}`, {
    method: 'PUT',
    auth: true,
    body: JSON.stringify(post)
  })
}

export function deletePost(id) {
  return request(`/api/admin/posts/${id}`, {
    method: 'DELETE',
    auth: true
  })
}

export function restorePost(id) {
  return request(`/api/admin/posts/${id}/restore`, {
    method: 'POST',
    auth: true
  })
}

export function purgePost(id) {
  return request(`/api/admin/posts/${id}/purge`, {
    method: 'DELETE',
    auth: true
  })
}

export function uploadCover(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request('/api/uploads/covers', {
    method: 'POST',
    auth: true,
    body: formData
  })
}

export function uploadContentImage(file) {
  const formData = new FormData()
  formData.append('file', file)
  return request('/api/uploads/images', {
    method: 'POST',
    auth: true,
    body: formData
  })
}

export function listPostRevisions(id, filters = {}) {
  const params = new URLSearchParams({
    page: String(filters.page ?? 0),
    size: String(filters.size ?? 10)
  })
  return request(`/api/admin/posts/${id}/revisions?${params}`, { auth: true })
}

export function restorePostRevision(id, revisionId) {
  return request(`/api/admin/posts/${id}/revisions/${revisionId}/restore`, {
    method: 'POST',
    auth: true
  })
}

export function getEditorDraft(key) {
  return request(`/api/admin/drafts/${key}`, { auth: true })
}

export function saveEditorDraft(key, payload) {
  return request(`/api/admin/drafts/${key}`, {
    method: 'PUT',
    auth: true,
    body: JSON.stringify({ payload })
  })
}

export function deleteEditorDraft(key) {
  return request(`/api/admin/drafts/${key}`, {
    method: 'DELETE',
    auth: true
  })
}
