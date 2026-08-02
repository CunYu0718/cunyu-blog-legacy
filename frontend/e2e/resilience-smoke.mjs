import { chromium } from 'playwright'
import { auditPage } from './accessibility.mjs'

const baseURL = process.env.BLOG_BASE_URL || 'http://127.0.0.1:5173'
const browser = await chromium.launch({
  executablePath: '/usr/bin/google-chrome',
  args: ['--no-sandbox']
})
const failures = []

function watchPage(page) {
  page.on('pageerror', (error) => failures.push(`page: ${error.message}`))
  page.on('console', (message) => {
    if (message.type() === 'error' && !message.text().startsWith('Failed to load resource:')) {
      failures.push(`console: ${message.text()}`)
    }
  })
}

async function failJson(route) {
  await route.fulfill({
    status: 503,
    contentType: 'application/json',
    body: JSON.stringify({ message: '故障降级回归测试' })
  })
}

try {
  const context = await browser.newContext({ baseURL, viewport: { width: 1280, height: 900 } })
  const page = await context.newPage()
  watchPage(page)

  const postsResponse = await page.request.get('/api/posts?size=1')
  if (!postsResponse.ok()) throw new Error(`unable to load an article fixture: ${postsResponse.status()}`)
  const posts = await postsResponse.json()
  const article = posts.content?.[0]
  if (!article?.slug) throw new Error('unable to find an article fixture')

  await page.route('**/api/posts/stats', failJson, { times: 1 })
  await page.goto('/', { waitUntil: 'networkidle' })
  await page.locator('.post-card').first().waitFor()
  await page.getByText('部分站点信息暂时无法加载，文章阅读不受影响。').waitFor()
  const homeAccessibilityIssue = await auditPage(page, 'home metadata error state')
  if (homeAccessibilityIssue) failures.push(homeAccessibilityIssue)

  await page.route(/\/api\/posts\/[^/]+\/comments(?:\?.*)?$/, failJson, { times: 1 })
  await page.route('**/api/posts/*/engagement', failJson, { times: 1 })
  await page.goto(`/posts/${encodeURIComponent(article.slug)}`, { waitUntil: 'networkidle' })
  await page.locator('.post-detail h1').waitFor()
  await page.getByText('评论暂时无法加载，请稍后重试。').waitFor()
  await page.getByText('互动状态暂时无法加载，文章阅读不受影响。').waitFor()
  const articleAccessibilityIssue = await auditPage(page, 'article supplement error state')
  if (articleAccessibilityIssue) failures.push(articleAccessibilityIssue)

  await page.getByRole('button', { name: '重试' }).click()
  await page.getByText('评论暂时无法加载，请稍后重试。').waitFor({ state: 'hidden' })
  await page.getByText('互动状态暂时无法加载，文章阅读不受影响。').waitFor({ state: 'hidden' })

  if (failures.length) throw new Error(failures.join('\n'))
  console.log(JSON.stringify({
    homeMetadataFailure: 'article feed remained usable',
    articleSupplementFailure: 'article remained readable',
    retry: 'comments and engagement recovered',
    accessibilityViolations: 0,
    consoleErrors: 0
  }, null, 2))
  await context.close()
} finally {
  await browser.close()
}
