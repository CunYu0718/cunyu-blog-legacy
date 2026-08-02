(() => {
  let savedTheme = ''
  try {
    savedTheme = window.localStorage.getItem('blog-theme') || ''
  } catch {
    // Continue with the operating-system preference when storage is unavailable.
  }
  const prefersDark = window.matchMedia('(prefers-color-scheme: dark)').matches
  document.documentElement.dataset.theme = ['light', 'dark'].includes(savedTheme)
    ? savedTheme
    : (prefersDark ? 'dark' : 'light')
})()
