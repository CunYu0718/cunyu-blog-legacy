const STORAGE_KEY = 'blog-reading-history-v1'
const MAX_ENTRIES = 6

export function getReadingHistory(storage = globalThis.localStorage) {
  try {
    const parsed = JSON.parse(storage?.getItem(STORAGE_KEY) || '[]')
    if (!Array.isArray(parsed)) return []
    return parsed.filter(isValidEntry).slice(0, MAX_ENTRIES)
  } catch {
    return []
  }
}

export function saveReadingProgress(post, progress, storage = globalThis.localStorage) {
  if (!post?.path || !post?.title) return []
  const nextEntry = {
    path: String(post.path).slice(0, 220),
    title: String(post.title).slice(0, 120),
    category: String(post.category || 'Notes').slice(0, 40),
    progress: Math.round(Math.min(100, Math.max(0, Number(progress) || 0))),
    updatedAt: new Date().toISOString()
  }
  const next = [nextEntry, ...getReadingHistory(storage).filter((entry) => entry.path !== nextEntry.path)]
    .slice(0, MAX_ENTRIES)
  try {
    storage?.setItem(STORAGE_KEY, JSON.stringify(next))
  } catch {
    // Reading remains fully available when device storage is disabled or full.
  }
  return next
}

export function clearReadingHistory(storage = globalThis.localStorage) {
  try {
    storage?.removeItem(STORAGE_KEY)
  } catch {
    // Treat unavailable storage as an already-cleared history.
  }
}

function isValidEntry(entry) {
  return entry && typeof entry.path === 'string' && entry.path.startsWith('/posts/') && typeof entry.title === 'string' && typeof entry.progress === 'number'
}
