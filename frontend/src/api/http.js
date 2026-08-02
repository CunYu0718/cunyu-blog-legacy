import { clearSession } from '../stores/auth'

export const JSON_HEADERS = {
  'Content-Type': 'application/json'
}

export async function request(url, options = {}) {
  const { timeoutMs = 20000, ...fetchOptions } = options
  const isFormData = typeof FormData !== 'undefined' && options.body instanceof FormData
  const headers = {
    ...(options.body && !isFormData ? JSON_HEADERS : {}),
    ...(options.headers || {})
  }

  const controller = new AbortController()
  const timeout = globalThis.setTimeout(() => controller.abort(), timeoutMs)
  let response
  try {
    response = await fetch(url, {
      ...fetchOptions,
      headers,
      credentials: 'same-origin',
      signal: controller.signal
    })
  } catch (error) {
    if (error?.name === 'AbortError') {
      throw new Error('请求超时，请检查网络后重试')
    }
    throw new Error('网络连接失败，请稍后重试')
  } finally {
    globalThis.clearTimeout(timeout)
  }

  if (!response.ok) {
    const error = await response.json().catch(() => ({ message: '请求失败' }))
    if (response.status === 401) {
      clearSession()
    }
    throw new Error(error.message || '请求失败')
  }

  if ([202, 204, 205].includes(response.status) && !response.headers.get('content-type')) {
    return null
  }
  const text = await response.text()
  return text ? JSON.parse(text) : null
}
