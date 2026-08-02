import { auditPage } from './accessibility.mjs'
import { launchTestBrowser } from './browser.mjs'
import { devices } from 'playwright'

const baseURL = process.env.BLOG_BASE_URL || 'http://127.0.0.1:5173'
const { browserName, browser } = await launchTestBrowser()
const failures = []

function watchPage(page) {
  page.on('pageerror', (error) => failures.push(`page: ${error.message}`))
  page.on('console', (message) => {
    if (message.type() === 'error' && !message.text().startsWith('Failed to load resource:')) {
      failures.push(`console: ${message.text()}`)
    }
  })
}

async function checkOverflow(page, name) {
  const { viewport, content } = await page.evaluate(() => ({
    viewport: document.documentElement.clientWidth,
    content: document.documentElement.scrollWidth
  }))
  if (content > viewport + 1) failures.push(`${name}: horizontal overflow ${content} > ${viewport}`)
}

async function checkAccessibility(page, name) {
  const issue = await auditPage(page, `${browserName} ${name}`)
  if (issue) failures.push(issue)
}

try {
  const desktop = await browser.newContext({ baseURL, viewport: { width: 1280, height: 900 } })
  const page = await desktop.newPage()
  watchPage(page)

  const postsResponse = await page.request.get('/api/posts?size=1')
  if (!postsResponse.ok()) throw new Error(`unable to load article fixture: ${postsResponse.status()}`)
  const posts = await postsResponse.json()
  const article = posts.content?.[0]
  if (!article?.slug) throw new Error('unable to find article fixture')

  await page.goto('/', { waitUntil: 'networkidle' })
  await page.getByRole('heading', { name: '村雨博客', exact: true }).waitFor()
  await page.locator('.post-card').first().waitFor()
  await checkOverflow(page, 'desktop home')
  await checkAccessibility(page, 'desktop home')

  await page.goto(`/posts/${encodeURIComponent(article.slug)}`, { waitUntil: 'networkidle' })
  await page.locator('.post-detail h1').waitFor()
  await page.getByRole('button', { name: '复制链接' }).waitFor()
  await page.getByRole('button', { name: '打印阅读' }).waitFor()
  await checkOverflow(page, 'desktop article')
  await checkAccessibility(page, 'desktop article')

  await page.goto('/archives', { waitUntil: 'networkidle' })
  await page.getByRole('heading', { name: '文章归档' }).waitFor()
  await checkOverflow(page, 'desktop archives')
  await checkAccessibility(page, 'desktop archives')

  await page.goto('/login', { waitUntil: 'networkidle' })
  await page.getByRole('heading', { name: '登录账号' }).waitFor()
  await checkOverflow(page, 'desktop login')
  await checkAccessibility(page, 'desktop login')
  await desktop.close()

  const mobileProfile = browserName === 'webkit'
    ? { ...devices['iPhone 13'], baseURL }
    : { baseURL, viewport: { width: 320, height: 844 } }
  const mobile = await browser.newContext(mobileProfile)
  const mobilePage = await mobile.newPage()
  watchPage(mobilePage)
  await mobilePage.goto('/', { waitUntil: 'networkidle' })
  await mobilePage.getByRole('button', { name: '打开导航菜单' }).click()
  await mobilePage.getByRole('navigation').getByRole('link', { name: '关于' }).waitFor()
  await checkOverflow(mobilePage, 'mobile home')
  await checkAccessibility(mobilePage, 'mobile home')
  await mobile.close()

  if (failures.length) throw new Error(failures.join('\n'))
  console.log(JSON.stringify({
    browser: browserName,
    pages: ['home', 'article', 'archives', 'login'],
    viewports: ['1280x900', browserName === 'webkit' ? 'iPhone 13 emulation' : '320x844'],
    accessibilityViolations: 0,
    consoleErrors: 0,
    horizontalOverflows: 0
  }, null, 2))
} finally {
  await browser.close()
}
