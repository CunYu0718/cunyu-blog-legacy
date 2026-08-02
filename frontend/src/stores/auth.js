import { computed, reactive } from 'vue'

const STORAGE_KEY = 'blog-auth-session'

function readSession() {
  try {
    return JSON.parse(localStorage.getItem(STORAGE_KEY)) || {}
  } catch {
    return {}
  }
}

const saved = readSession()

export const authState = reactive({
  user: saved.user || null,
  expiresAt: saved.expiresAt || ''
})

export const isAuthenticated = computed(() => Boolean(authState.user && !isSessionExpired()))
export const isAdmin = computed(() => isAuthenticated.value && authState.user?.role === 'ADMIN')
export const canWrite = computed(() => isAuthenticated.value && ['ADMIN', 'EDITOR'].includes(authState.user?.role))
export const isStaff = computed(() => isAuthenticated.value && ['ADMIN', 'EDITOR', 'VIEWER'].includes(authState.user?.role))

export function isSessionExpired() {
  if (!authState.expiresAt) return false
  const expiresAt = new Date(authState.expiresAt).getTime()
  return !Number.isFinite(expiresAt) || expiresAt <= Date.now()
}

export function setSession(session) {
  authState.user = session.user
  authState.expiresAt = session.expiresAt
  persistSession()
}

export function refreshUser(user) {
  authState.user = user
  authState.expiresAt = ''
  persistSession()
}

export function clearSession() {
  authState.user = null
  authState.expiresAt = ''
  try {
    localStorage.removeItem(STORAGE_KEY)
  } catch {
    // In-memory logout still succeeds when browser storage is unavailable.
  }
}

function persistSession() {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify({
      user: authState.user,
      expiresAt: authState.expiresAt
    }))
  } catch {
    // The secure cookie remains authoritative; keep the current session in memory.
  }
}
