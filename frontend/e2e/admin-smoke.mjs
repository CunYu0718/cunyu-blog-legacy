import { mkdirSync } from 'node:fs'
import { chromium } from 'playwright'
import { auditPage } from './accessibility.mjs'

const baseURL = process.env.BLOG_BASE_URL || 'https://cunyu.xyz'
const username = process.env.BLOG_ADMIN_USERNAME || 'admin'
const password = process.env.BLOG_ADMIN_PASSWORD
const outputDir = new URL('../test-results/', import.meta.url).pathname

if (!password) {
  throw new Error('BLOG_ADMIN_PASSWORD is required')
}

mkdirSync(outputDir, { recursive: true })

const browser = await chromium.launch({
  executablePath: '/usr/bin/google-chrome',
  args: ['--no-sandbox']
})

const errors = []

function watchPage(page) {
  page.on('pageerror', (error) => errors.push(`page: ${error.message}`))
  page.on('console', (message) => {
    if (message.type() === 'error' && !message.text().startsWith('Failed to load resource:')) {
      errors.push(`console: ${message.text()}`)
    }
  })
  page.on('response', (response) => {
    if (response.status() >= 500) {
      errors.push(`response: ${response.status()} ${response.url()}`)
    }
  })
}

async function checkAccessibility(page, name) {
  const issue = await auditPage(page, name)
  if (issue) errors.push(issue)
}

async function assertNoPageOverflow(page, name) {
  const metrics = await page.evaluate(() => ({
    width: document.documentElement.clientWidth,
    scrollWidth: document.documentElement.scrollWidth
  }))
  if (metrics.scrollWidth > metrics.width + 1) {
    throw new Error(`${name} overflows horizontally: ${metrics.scrollWidth}px > ${metrics.width}px`)
  }
}

async function assertPageTitle(page, expected) {
  const actual = await page.title()
  const fullTitle = expected === '村雨博客' ? expected : `${expected} · 村雨博客`
  if (actual !== fullTitle) {
    throw new Error(`unexpected page title: ${actual}; expected ${fullTitle}`)
  }
}

async function assertFixedHeroBackground(page) {
  const background = page.locator('.hero-background')
  const initialTop = await background.evaluate((element) => element.getBoundingClientRect().top)
  await page.evaluate(() => window.scrollTo(0, 320))
  await page.waitForTimeout(100)
  const scrolledTop = await background.evaluate((element) => element.getBoundingClientRect().top)
  if (Math.abs(initialTop - scrolledTop) > 1) {
    throw new Error(`hero background is not fixed: ${initialTop}px -> ${scrolledTop}px`)
  }
  await page.evaluate(() => window.scrollTo(0, 0))
}

function userFixture(id, username, displayName) {
  return {
    id,
    username,
    displayName,
    email: `${username}@example.test`,
    emailVerified: true,
    role: 'USER',
    enabled: true,
    totpEnabled: false,
    lastLoginAt: null,
    createdAt: '2026-08-01T08:00:00+08:00',
    updatedAt: '2026-08-01T08:00:00+08:00'
  }
}

function revisionFixture(id, title, createdAt) {
  return {
    id,
    postId: 1,
    editorName: '回归编辑者',
    title,
    status: 'DRAFT',
    createdAt
  }
}

try {
  const desktop = await browser.newContext({
    baseURL,
    viewport: { width: 1440, height: 1000 }
  })
  const page = await desktop.newPage()
  watchPage(page)

  await page.goto('/', { waitUntil: 'networkidle' })
  await page.getByRole('heading', { name: '村雨博客', exact: true }).waitFor()
  await checkAccessibility(page, 'desktop home')
  await assertFixedHeroBackground(page)
  await page.screenshot({ path: `${outputDir}home-desktop.png`, fullPage: true })
  await assertNoPageOverflow(page, 'desktop home')

  const publicMobile = await browser.newContext({
    baseURL,
    viewport: { width: 320, height: 844 },
    deviceScaleFactor: 1
  })
  const publicMobilePage = await publicMobile.newPage()
  watchPage(publicMobilePage)
  await publicMobilePage.goto('/', { waitUntil: 'networkidle' })
  await publicMobilePage.getByRole('heading', { name: '村雨博客', exact: true }).waitFor()
  await publicMobilePage.getByRole('button', { name: '打开导航菜单' }).click()
  await publicMobilePage.getByRole('navigation').getByRole('link', { name: '关于' }).waitFor()
  await checkAccessibility(publicMobilePage, 'mobile home')
  await publicMobilePage.screenshot({ path: `${outputDir}home-mobile.png`, fullPage: true })
  await assertNoPageOverflow(publicMobilePage, 'mobile home')
  await publicMobile.close()

  await page.goto('/login', { waitUntil: 'networkidle' })
  await page.screenshot({ path: `${outputDir}login-desktop.png`, fullPage: true })
  await assertNoPageOverflow(page, 'desktop login')

  await page.goto('/register', { waitUntil: 'networkidle' })
  await page.getByRole('heading', { name: '注册普通用户' }).waitFor()
  await assertNoPageOverflow(page, 'desktop register')

  await page.goto('/forgot-password', { waitUntil: 'networkidle' })
  await page.getByRole('heading', { name: '找回密码' }).waitFor()
  await assertNoPageOverflow(page, 'desktop forgot password')

  await page.goto('/reset-password?token=e2e-placeholder', { waitUntil: 'networkidle' })
  await page.getByRole('heading', { name: '设置新密码' }).waitFor()
  await assertNoPageOverflow(page, 'desktop reset password')

  await page.goto('/login', { waitUntil: 'networkidle' })

  await page.getByLabel('用户名').fill(username)
  await page.getByLabel('密码').fill(password)
  const loginResponsePromise = page.waitForResponse((response) => response.url().endsWith('/api/auth/login'))
  await page.getByRole('button', { name: '登录' }).click()
  const loginResponse = await loginResponsePromise
  if (!loginResponse.ok()) {
    throw new Error(`login failed with ${loginResponse.status()}: ${await loginResponse.text()}`)
  }
  await page.waitForURL('**/admin')
  await page.locator('.metric-card').first().waitFor()
  await assertPageTitle(page, '管理后台')
  await checkAccessibility(page, 'desktop dashboard')
  await page.screenshot({ path: `${outputDir}dashboard-desktop.png`, fullPage: true })
  await assertNoPageOverflow(page, 'desktop dashboard')

  await page.goto('/account', { waitUntil: 'networkidle' })
  await page.getByRole('heading', { name: '个人中心' }).waitFor()
  await assertPageTitle(page, '个人中心')
  await checkAccessibility(page, 'desktop account')
  await assertNoPageOverflow(page, 'desktop account')

  await page.goto('/admin/posts', { waitUntil: 'networkidle' })
  await page.getByRole('heading', { name: '文章管理' }).waitFor()
  await assertPageTitle(page, '文章管理')
  await checkAccessibility(page, 'desktop posts')
  await page.screenshot({ path: `${outputDir}posts-desktop.png`, fullPage: true })
  await assertNoPageOverflow(page, 'desktop posts')

  await page.goto('/admin/posts/new', { waitUntil: 'networkidle' })
  await page.getByRole('heading', { name: '新建文章' }).waitFor()
  await assertPageTitle(page, '新建文章')
  await checkAccessibility(page, 'desktop editor')
  await page.screenshot({ path: `${outputDir}editor-desktop.png`, fullPage: true })
  await assertNoPageOverflow(page, 'desktop editor')

  const revisionListRoute = (url) => url.pathname === '/api/admin/posts/1/revisions'
  let olderRevisionAttempts = 0
  await page.route(revisionListRoute, async (route) => {
    const requestUrl = new URL(route.request().url())
    const pageNumber = Number(requestUrl.searchParams.get('page') || 0)
    if (pageNumber === 1 && olderRevisionAttempts++ === 0) {
      await route.fulfill({
        status: 429,
        contentType: 'application/json',
        body: JSON.stringify({ message: '版本历史临时不可用' })
      })
      return
    }
    const content = pageNumber === 0
      ? [revisionFixture(8802, '历史版本第 1 页', '2026-08-01T09:00:00+08:00')]
      : [revisionFixture(8801, '历史版本第 2 页', '2026-08-01T08:00:00+08:00')]
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        content,
        page: pageNumber,
        size: 10,
        totalElements: 2,
        totalPages: 2,
        first: pageNumber === 0,
        last: pageNumber === 1
      })
    })
  })
  await page.goto('/admin/posts/1/edit', { waitUntil: 'networkidle' })
  await page.getByText('历史版本第 1 页').waitFor()
  await page.getByRole('button', { name: '加载更早版本' }).click()
  await page.getByText('版本历史临时不可用').waitFor()
  await page.getByRole('button', { name: '重试' }).click()
  await page.getByText('历史版本第 2 页').waitFor()
  await page.getByText('已显示 2 / 2 个版本').waitFor()
  await checkAccessibility(page, 'desktop revision pagination')
  await assertNoPageOverflow(page, 'desktop revision pagination')
  await page.unroute(revisionListRoute)

  const userListRoute = (url) => url.pathname === '/api/users'
  let secondUserPageAttempts = 0
  await page.route(userListRoute, async (route) => {
    const requestUrl = new URL(route.request().url())
    const pageNumber = Number(requestUrl.searchParams.get('page') || 0)
    if (pageNumber === 1 && secondUserPageAttempts++ === 0) {
      await route.fulfill({
        status: 429,
        contentType: 'application/json',
        body: JSON.stringify({ message: '用户分页临时不可用' })
      })
      return
    }
    const content = pageNumber === 0
      ? [userFixture(9901, 'first-page-user', '第一页用户')]
      : [userFixture(9902, 'second-page-user', '第二页用户')]
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        content,
        page: pageNumber,
        size: 12,
        totalElements: 13,
        totalPages: 2,
        first: pageNumber === 0,
        last: pageNumber === 1
      })
    })
  })
  await page.goto('/admin/users', { waitUntil: 'networkidle' })
  await page.getByText('第一页用户').waitFor()
  await page.getByRole('button', { name: '下一页' }).click()
  await page.getByText('用户分页临时不可用').waitFor()
  await page.getByRole('button', { name: '重新加载' }).click()
  await page.getByText('第二页用户').waitFor()
  await page.getByText('第 2 / 2 页 · 共 13 个账号').waitFor()
  await assertPageTitle(page, '用户管理')
  await checkAccessibility(page, 'desktop users pagination')
  await assertNoPageOverflow(page, 'desktop users pagination')
  await page.unroute(userListRoute)

  for (const target of [
    ['/admin/taxonomy', '分类标签'],
    ['/admin/comments', '评论审核'],
    ['/admin/security', '账号安全'],
    ['/admin/audit', '操作审计']
  ]) {
    await page.goto(target[0], { waitUntil: 'networkidle' })
    await page.getByRole('heading', { name: target[1] }).waitFor()
    await assertPageTitle(page, target[1])
    await checkAccessibility(page, `desktop ${target[0]}`)
    await assertNoPageOverflow(page, `desktop ${target[0]}`)
  }

  const storageState = await desktop.storageState()
  const mobile = await browser.newContext({
    baseURL,
    storageState,
    viewport: { width: 390, height: 844 },
    deviceScaleFactor: 1
  })
  const mobilePage = await mobile.newPage()
  watchPage(mobilePage)
  await mobilePage.goto('/admin/posts', { waitUntil: 'networkidle' })
  await mobilePage.getByRole('heading', { name: '文章管理' }).waitFor()
  await checkAccessibility(mobilePage, 'mobile posts')
  await mobilePage.screenshot({ path: `${outputDir}posts-mobile.png`, fullPage: true })
  await assertNoPageOverflow(mobilePage, 'mobile posts')

  await mobilePage.goto('/admin/posts/new', { waitUntil: 'networkidle' })
  await mobilePage.getByRole('heading', { name: '新建文章' }).waitFor()
  await checkAccessibility(mobilePage, 'mobile editor')
  await mobilePage.screenshot({ path: `${outputDir}editor-mobile.png`, fullPage: true })
  await assertNoPageOverflow(mobilePage, 'mobile editor')

  await mobilePage.goto('/admin/posts/1/edit', { waitUntil: 'networkidle' })
  await mobilePage.getByRole('heading', { name: '编辑文章' }).waitFor()
  await checkAccessibility(mobilePage, 'mobile editor history')
  await assertNoPageOverflow(mobilePage, 'mobile editor history')

  await mobilePage.goto('/account', { waitUntil: 'networkidle' })
  await mobilePage.getByRole('heading', { name: '个人中心' }).waitFor()
  await checkAccessibility(mobilePage, 'mobile account')
  await assertNoPageOverflow(mobilePage, 'mobile account')

  await mobile.close()

  const narrowMobile = await browser.newContext({
    baseURL,
    storageState,
    viewport: { width: 320, height: 844 },
    deviceScaleFactor: 1
  })
  const narrowUserPage = await narrowMobile.newPage()
  watchPage(narrowUserPage)
  await narrowUserPage.route(userListRoute, async (route) => {
    const requestUrl = new URL(route.request().url())
    const pageNumber = Number(requestUrl.searchParams.get('page') || 0)
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: JSON.stringify({
        content: [userFixture(9910 + pageNumber, `mobile-page-${pageNumber + 1}`, `移动端第 ${pageNumber + 1} 页用户`)],
        page: pageNumber,
        size: 12,
        totalElements: 13,
        totalPages: 2,
        first: pageNumber === 0,
        last: pageNumber === 1
      })
    })
  })
  await narrowUserPage.goto('/admin/users', { waitUntil: 'networkidle' })
  await narrowUserPage.getByText('移动端第 1 页用户').waitFor()
  await narrowUserPage.getByRole('button', { name: '下一页' }).click()
  await narrowUserPage.getByText('移动端第 2 页用户').waitFor()
  await narrowUserPage.getByText('第 2 / 2 页 · 共 13 个账号').waitFor()
  await checkAccessibility(narrowUserPage, '320px users pagination')
  await assertNoPageOverflow(narrowUserPage, '320px users pagination')
  await narrowMobile.close()

  await page.request.post('/api/auth/logout')
  await desktop.close()

  if (errors.length > 0) {
    throw new Error(errors.join('\n'))
  }

  console.log(JSON.stringify({
    pages: ['home', 'login', 'register', 'forgot-password', 'reset-password', 'dashboard', 'account', 'posts', 'editor', 'taxonomy', 'comments', 'users', 'security', 'audit'],
    viewports: ['1440x1000', '320x844', '390x844'],
    consoleErrors: 0,
    horizontalOverflows: 0,
    accessibilityViolations: 0,
    screenshots: 8
  }, null, 2))
} finally {
  await browser.close()
}
