import { mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import pixelmatch from 'pixelmatch'
import { PNG } from 'pngjs'
import { launchTestBrowser } from './browser.mjs'

const baseURL = process.env.BLOG_BASE_URL || 'http://127.0.0.1:5173'
const updateBaselines = process.env.UPDATE_VISUAL_BASELINES === 'true'
const baselineDir = new URL('./visual-baselines/', import.meta.url).pathname
const outputDir = new URL('../test-results/', import.meta.url).pathname
const maximumDifferenceRatio = 0.001
const results = []
const failures = []
const diagnostics = []

mkdirSync(baselineDir, { recursive: true })
mkdirSync(outputDir, { recursive: true })

const { browserName, browser } = await launchTestBrowser()

const posts = [
  {
    id: 101,
    slug: 'visual-regression-design-systems',
    title: '让设计系统成为长期维护的共同语言',
    summary: '用稳定的视觉规则、组件边界和回归检查，让每一次改动都更可控。',
    author: '村雨',
    category: '前端',
    tags: 'Vue,测试,设计系统',
    coverImageUrl: '/images/hero-anime-blue.jpg',
    readingMinutes: 8,
    publishedAt: '2026-07-18T08:00:00+08:00'
  },
  {
    id: 102,
    slug: 'visual-regression-reliable-delivery',
    title: '从一次发布到可重复的可靠交付',
    summary: '把构建、验证、备份和恢复串成可以重复执行的工程流程。',
    author: '村雨',
    category: '运维',
    tags: 'Spring Boot,部署,稳定性',
    coverImageUrl: '/images/hero-anime-blue.jpg',
    readingMinutes: 6,
    publishedAt: '2026-07-12T08:00:00+08:00'
  }
]

async function installPublicFixtures(page) {
  page.on('pageerror', (error) => {
    const issue = `page: ${error.message}`
    diagnostics.push(issue)
    failures.push(issue)
  })
  page.on('console', (message) => {
    if (message.type() !== 'error' || message.text().startsWith('Failed to load resource:')) return
    const issue = `console: ${message.text()}`
    diagnostics.push(issue)
    failures.push(issue)
  })
  await page.route((url) => url.pathname.startsWith('/api/'), async (route) => {
    const url = new URL(route.request().url())
    const path = url.pathname
    diagnostics.push(`request: ${path}`)
    if (path === '/api/auth/me') return json(route, 401, { message: 'Unauthenticated visual fixture' })
    if (path === '/api/site/capabilities') {
      return json(route, 200, { accountEmailEnabled: false, newsletterEnabled: false, commentNotificationsEnabled: false })
    }
    if (path === '/api/posts/featured') return json(route, 200, posts)
    if (path === '/api/posts/categories') return json(route, 200, ['前端', '运维', '随笔'])
    if (path === '/api/posts/tags') return json(route, 200, ['Vue', '测试', 'Spring Boot', '部署'])
    if (path === '/api/posts/stats') return json(route, 200, { posts: 12, categories: 3, tags: 8, totalReads: 2048 })
    if (path === '/api/posts') {
      return json(route, 200, {
        content: posts,
        page: 0,
        size: 10,
        totalElements: posts.length,
        totalPages: 1,
        first: true,
        last: true
      })
    }
    return json(route, 404, { message: `Missing visual fixture for ${path}` })
  })
}

function json(route, status, body) {
  return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) })
}

async function waitForImages(page) {
  await page.waitForFunction(() => [...document.images].every((image) => image.complete))
}

async function capture(page, name, options = {}) {
  await waitForImages(page)
  const image = await page.screenshot({ animations: 'disabled', caret: 'hide', ...options })
  compareSnapshot(name, image)
}

function compareSnapshot(name, actualBuffer) {
  const snapshotName = browserName === 'chromium' ? name : `${browserName}-${name}`
  const baselinePath = `${baselineDir}${snapshotName}.png`
  const actualPath = `${outputDir}${snapshotName}.actual.png`
  const diffPath = `${outputDir}${snapshotName}.diff.png`

  if (updateBaselines) {
    writeFileSync(baselinePath, actualBuffer)
    results.push({ name: snapshotName, status: 'updated', difference: '0.000%' })
    return
  }

  let baselineBuffer
  try {
    baselineBuffer = readFileSync(baselinePath)
  } catch {
    failures.push(`${snapshotName}: baseline is missing; update the ${browserName} visual baselines after reviewing the page`)
    writeFileSync(actualPath, actualBuffer)
    return
  }

  const baseline = PNG.sync.read(baselineBuffer)
  const actual = PNG.sync.read(actualBuffer)
  if (baseline.width !== actual.width || baseline.height !== actual.height) {
    failures.push(`${snapshotName}: dimensions changed from ${baseline.width}x${baseline.height} to ${actual.width}x${actual.height}`)
    writeFileSync(actualPath, actualBuffer)
    return
  }

  const diff = new PNG({ width: actual.width, height: actual.height })
  const changedPixels = pixelmatch(
    baseline.data,
    actual.data,
    diff.data,
    actual.width,
    actual.height,
    { threshold: 0.15, includeAA: false }
  )
  const differenceRatio = changedPixels / (actual.width * actual.height)
  results.push({ name: snapshotName, status: differenceRatio <= maximumDifferenceRatio ? 'passed' : 'failed', difference: `${(differenceRatio * 100).toFixed(3)}%` })
  if (differenceRatio > maximumDifferenceRatio) {
    failures.push(`${snapshotName}: ${(differenceRatio * 100).toFixed(3)}% of pixels changed (limit ${(maximumDifferenceRatio * 100).toFixed(3)}%)`)
    writeFileSync(actualPath, actualBuffer)
    writeFileSync(diffPath, PNG.sync.write(diff))
  }
}

try {
  const desktop = await browser.newContext({
    baseURL,
    viewport: { width: 1280, height: 900 },
    colorScheme: 'light',
    reducedMotion: 'reduce'
  })
  await desktop.addInitScript(() => localStorage.setItem('blog-theme', 'light'))
  const desktopPage = await desktop.newPage()
  await installPublicFixtures(desktopPage)
  await desktopPage.goto('/', { waitUntil: 'networkidle' })
  try {
    await desktopPage.locator('.post-card').first().waitFor({ timeout: 10_000 })
  } catch {
    const pageText = await desktopPage.locator('body').innerText().catch(() => '')
    throw new Error(`visual home fixture did not render\n${diagnostics.join('\n')}\npage text: ${pageText.slice(0, 800)}`)
  }
  await capture(desktopPage, 'home-desktop-light')
  await desktopPage.goto('/login', { waitUntil: 'networkidle' })
  await desktopPage.getByRole('heading', { name: '登录账号' }).waitFor()
  await capture(desktopPage, 'login-desktop-light')
  await desktop.close()

  const mobile = await browser.newContext({
    baseURL,
    viewport: { width: 390, height: 844 },
    colorScheme: 'dark',
    reducedMotion: 'reduce'
  })
  await mobile.addInitScript(() => localStorage.setItem('blog-theme', 'dark'))
  const mobilePage = await mobile.newPage()
  await installPublicFixtures(mobilePage)
  await mobilePage.goto('/', { waitUntil: 'networkidle' })
  await mobilePage.getByRole('button', { name: '打开导航菜单' }).click()
  await capture(mobilePage, 'home-mobile-dark-navigation')
  await mobile.close()

  if (failures.length) throw new Error(`Visual regression failed:\n${failures.join('\n')}`)
  console.log(JSON.stringify({ browser: browserName, mode: updateBaselines ? 'update' : 'compare', threshold: `${maximumDifferenceRatio * 100}%`, snapshots: results }, null, 2))
} finally {
  await browser.close()
}
