import { chromium } from 'playwright'
import { auditPage } from './accessibility.mjs'

const baseURL = process.env.BLOG_BASE_URL || 'http://127.0.0.1:5173'
const browser = await chromium.launch({
  executablePath: '/usr/bin/google-chrome',
  args: ['--no-sandbox']
})
const violations = []

try {
  const context = await browser.newContext({ baseURL, viewport: { width: 1440, height: 1000 } })
  const page = await context.newPage()
  const postsResponse = await page.request.get('/api/posts?size=1')
  if (!postsResponse.ok()) throw new Error(`unable to load article fixture: ${postsResponse.status()}`)
  const posts = await postsResponse.json()
  const article = posts.content?.[0]
  if (!article?.slug) throw new Error('unable to find article fixture')

  const pages = [
    ['home', '/'],
    ['article', `/posts/${encodeURIComponent(article.slug)}`],
    ['archives', '/archives'],
    ['author archive', `/authors/${encodeURIComponent(article.author)}`],
    ['login', '/login'],
    ['register', '/register'],
    ['forgot-password', '/forgot-password'],
    ['about', '/about'],
    ['privacy', '/privacy'],
    ['not-found', '/accessibility-check-not-found']
  ]

  for (const [name, path] of pages) {
    await page.goto(path, { waitUntil: 'networkidle' })
    const issue = await auditPage(page, name)
    if (issue) violations.push(issue)
  }

  await context.close()

  const dark = await browser.newContext({
    baseURL,
    viewport: { width: 1440, height: 1000 },
    colorScheme: 'dark'
  })
  await dark.addInitScript(() => localStorage.setItem('blog-theme', 'dark'))
  const darkPage = await dark.newPage()
  const darkPages = [
    ['dark home', '/'],
    ['dark article', `/posts/${encodeURIComponent(article.slug)}`],
    ['dark archives', '/archives'],
    ['dark login', '/login']
  ]
  for (const [name, path] of darkPages) {
    await darkPage.goto(path, { waitUntil: 'networkidle' })
    const issue = await auditPage(darkPage, name)
    if (issue) violations.push(issue)
  }
  await dark.close()

  const mobile = await browser.newContext({ baseURL, viewport: { width: 320, height: 844 } })
  const mobilePage = await mobile.newPage()
  await mobilePage.goto('/', { waitUntil: 'networkidle' })
  await mobilePage.getByRole('button', { name: '打开导航菜单' }).click()
  const mobileIssue = await auditPage(mobilePage, 'mobile home with navigation')
  if (mobileIssue) violations.push(mobileIssue)
  await mobile.close()

  const darkMobile = await browser.newContext({
    baseURL,
    viewport: { width: 320, height: 844 },
    colorScheme: 'dark'
  })
  await darkMobile.addInitScript(() => localStorage.setItem('blog-theme', 'dark'))
  const darkMobilePage = await darkMobile.newPage()
  await darkMobilePage.goto('/', { waitUntil: 'networkidle' })
  await darkMobilePage.getByRole('button', { name: '打开导航菜单' }).click()
  const darkMobileIssue = await auditPage(darkMobilePage, 'dark mobile home with navigation')
  if (darkMobileIssue) violations.push(darkMobileIssue)
  await darkMobile.close()

  if (violations.length) throw new Error(violations.join('\n\n'))

  console.log(JSON.stringify({
    pages: pages.map(([name]) => name),
    darkPages: darkPages.map(([name]) => name),
    mobileNavigation: ['light', 'dark'],
    standard: 'WCAG 2.1 A/AA',
    violations: 0
  }, null, 2))
} finally {
  await browser.close()
}
