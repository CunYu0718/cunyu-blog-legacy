export function resolveInitialDarkMode({ storage, matchMedia } = {}) {
  const browserStorage = storage ?? globalThis.window?.localStorage
  let savedTheme = ''
  try {
    savedTheme = browserStorage?.getItem('blog-theme') || ''
  } catch {
    // Fall back to the operating-system preference when storage is unavailable.
  }
  if (savedTheme === 'dark') return true
  if (savedTheme === 'light') return false

  const browserMatchMedia = matchMedia ?? globalThis.window?.matchMedia?.bind(globalThis.window)
  return Boolean(browserMatchMedia?.('(prefers-color-scheme: dark)').matches)
}

export function applyThemePreference(enabled, { root, storage } = {}) {
  const documentRoot = root ?? globalThis.document?.documentElement
  if (documentRoot) documentRoot.dataset.theme = enabled ? 'dark' : 'light'

  const browserStorage = storage ?? globalThis.window?.localStorage
  try {
    browserStorage?.setItem('blog-theme', enabled ? 'dark' : 'light')
  } catch {
    // The selected theme still applies for this page when storage is unavailable.
  }
}
