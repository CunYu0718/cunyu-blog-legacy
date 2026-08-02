import { request } from './http'

export function getAdminStats() {
  return request('/api/admin/stats', {
    auth: true
  })
}

export function getAdminAnalytics() {
  return request('/api/admin/stats/analytics', {
    auth: true
  })
}

export function getTaxonomy() {
  return request('/api/admin/taxonomy', {
    auth: true
  })
}

export function renameCategory(source, target) {
  return request('/api/admin/taxonomy/categories/rename', {
    method: 'POST',
    auth: true,
    body: JSON.stringify({ source, target })
  })
}

export function deleteCategory(source, fallback = '未分类') {
  return request('/api/admin/taxonomy/categories/delete', {
    method: 'POST',
    auth: true,
    body: JSON.stringify({ source, fallback })
  })
}

export function renameTag(source, target) {
  return request('/api/admin/taxonomy/tags/rename', {
    method: 'POST',
    auth: true,
    body: JSON.stringify({ source, target })
  })
}

export function deleteTag(source) {
  return request('/api/admin/taxonomy/tags/delete', {
    method: 'POST',
    auth: true,
    body: JSON.stringify({ source })
  })
}

export function listAuditLogs(page = 0, size = 30) {
  return request(`/api/admin/audit?page=${page}&size=${size}`, { auth: true })
}
