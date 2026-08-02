import { chromium, firefox, webkit } from 'playwright'

const engines = { chromium, firefox, webkit }

export async function launchTestBrowser() {
  const browserName = process.env.BLOG_BROWSER || 'chromium'
  const browserType = engines[browserName]
  if (!browserType) throw new Error(`Unsupported BLOG_BROWSER: ${browserName}`)

  const launchOptions = browserName === 'chromium'
    ? { executablePath: '/usr/bin/google-chrome', args: ['--no-sandbox'] }
    : {}
  return {
    browserName,
    browser: await browserType.launch(launchOptions)
  }
}
