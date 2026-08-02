import { once } from 'node:events'
import { spawn } from 'node:child_process'
import { chromium } from 'playwright'

const previewPort = Number(process.env.BLOG_PERFORMANCE_PORT || 15175)
const externalBaseURL = process.env.BLOG_PERFORMANCE_BASE_URL
const baseURL = externalBaseURL || `http://127.0.0.1:${previewPort}`
const budget = {
  firstContentfulPaintMs: 1_800,
  largestContentfulPaintMs: 2_500,
  cumulativeLayoutShift: 0.1,
  totalBlockingTimeMs: 250,
  encodedResourcesBytes: 650_000,
  encodedScriptsBytes: 350_000,
  resourceCount: 30
}
const failures = []
let preview
let previewOutput = ''

const post = {
  id: 401,
  slug: 'performance-budget-fixture',
  title: '用性能预算守住长期体验',
  summary: '通过稳定的实验室指标及时发现首屏、布局和主线程性能回退。',
  author: '村雨',
  category: '前端',
  tags: '性能,测试',
  coverImageUrl: '/images/hero-anime-blue.jpg',
  readingMinutes: 5,
  publishedAt: '2026-07-24T08:00:00+08:00'
}

function json(route, status, body) {
  return route.fulfill({ status, contentType: 'application/json', body: JSON.stringify(body) })
}

async function installFixtures(page) {
  page.on('pageerror', (error) => failures.push(`page: ${error.message}`))
  page.on('console', (message) => {
    if (message.type() === 'error' && !message.text().startsWith('Failed to load resource:')) {
      failures.push(`console: ${message.text()}`)
    }
  })
  await page.route((url) => url.pathname.startsWith('/api/'), async (route) => {
    const path = new URL(route.request().url()).pathname
    if (path === '/api/auth/me') return json(route, 401, { message: 'Unauthenticated performance fixture' })
    if (path === '/api/site/capabilities') {
      return json(route, 200, { accountEmailEnabled: false, newsletterEnabled: false, commentNotificationsEnabled: false })
    }
    if (path === '/api/posts/featured') return json(route, 200, [post])
    if (path === '/api/posts/categories') return json(route, 200, ['前端'])
    if (path === '/api/posts/tags') return json(route, 200, ['性能', '测试'])
    if (path === '/api/posts/stats') return json(route, 200, { posts: 1, categories: 1, tags: 2, totalReads: 128 })
    if (path === '/api/posts') {
      return json(route, 200, {
        content: [post],
        page: 0,
        size: 10,
        totalElements: 1,
        totalPages: 1,
        first: true,
        last: true
      })
    }
    return json(route, 404, { message: `Missing performance fixture for ${path}` })
  })
}

async function startPreview() {
  if (externalBaseURL) return
  preview = spawn(
    process.execPath,
    ['node_modules/vite/bin/vite.js', 'preview', '--host', '127.0.0.1', '--port', String(previewPort), '--strictPort'],
    { cwd: new URL('../', import.meta.url).pathname, stdio: ['ignore', 'pipe', 'pipe'] }
  )
  preview.stdout.on('data', (chunk) => { previewOutput += chunk })
  preview.stderr.on('data', (chunk) => { previewOutput += chunk })
  for (let attempt = 0; attempt < 60; attempt++) {
    if (preview.exitCode !== null) throw new Error(`preview exited before becoming ready\n${previewOutput}`)
    try {
      const response = await fetch(baseURL)
      if (response.ok) return
    } catch {
      // The preview can take a moment to bind its local port.
    }
    await new Promise((resolve) => setTimeout(resolve, 250))
  }
  throw new Error(`preview did not become ready\n${previewOutput}`)
}

async function stopPreview() {
  if (!preview || preview.exitCode !== null) return
  preview.kill('SIGTERM')
  await Promise.race([once(preview, 'exit'), new Promise((resolve) => setTimeout(resolve, 2_000))])
  if (preview.exitCode === null) preview.kill('SIGKILL')
}

function checkMetric(name, actual, maximum) {
  if (!Number.isFinite(actual) || actual < 0 || actual > maximum) {
    failures.push(`${name}: ${actual} exceeds ${maximum}`)
  }
}

await startPreview()
const browser = await chromium.launch({ executablePath: '/usr/bin/google-chrome', args: ['--no-sandbox'] })

try {
  const context = await browser.newContext({ baseURL, viewport: { width: 1280, height: 900 }, reducedMotion: 'reduce' })
  const page = await context.newPage()
  await page.addInitScript(() => {
    window.__blogPerformance = { cumulativeLayoutShift: 0, largestContentfulPaint: 0, totalBlockingTime: 0 }
    new PerformanceObserver((list) => {
      for (const entry of list.getEntries()) {
        if (!entry.hadRecentInput) window.__blogPerformance.cumulativeLayoutShift += entry.value
      }
    }).observe({ type: 'layout-shift', buffered: true })
    new PerformanceObserver((list) => {
      const entries = list.getEntries()
      const latest = entries[entries.length - 1]
      if (latest) window.__blogPerformance.largestContentfulPaint = latest.startTime
    }).observe({ type: 'largest-contentful-paint', buffered: true })
    new PerformanceObserver((list) => {
      for (const entry of list.getEntries()) {
        window.__blogPerformance.totalBlockingTime += Math.max(0, entry.duration - 50)
      }
    }).observe({ type: 'longtask', buffered: true })
  })
  await installFixtures(page)

  const cdp = await context.newCDPSession(page)
  await cdp.send('Network.enable')
  await cdp.send('Network.setCacheDisabled', { cacheDisabled: true })
  await cdp.send('Network.emulateNetworkConditions', {
    offline: false,
    latency: 100,
    downloadThroughput: 1_600_000 / 8,
    uploadThroughput: 750_000 / 8,
    connectionType: 'cellular3g'
  })

  await page.goto('/', { waitUntil: 'networkidle' })
  await page.locator('.post-card').first().waitFor()
  await page.waitForFunction(() => [...document.images].every((image) => image.complete))
  await page.waitForTimeout(500)

  const metrics = await page.evaluate(() => {
    const resources = performance.getEntriesByType('resource')
    const paint = performance.getEntriesByName('first-contentful-paint')[0]
    const encodedResourcesBytes = resources.reduce((total, entry) => total + entry.encodedBodySize, 0)
    const encodedScriptsBytes = resources
      .filter((entry) => entry.initiatorType === 'script' || new URL(entry.name).pathname.endsWith('.js'))
      .reduce((total, entry) => total + entry.encodedBodySize, 0)
    return {
      firstContentfulPaintMs: paint?.startTime ?? -1,
      largestContentfulPaintMs: window.__blogPerformance.largestContentfulPaint || -1,
      cumulativeLayoutShift: window.__blogPerformance.cumulativeLayoutShift,
      totalBlockingTimeMs: window.__blogPerformance.totalBlockingTime,
      encodedResourcesBytes,
      encodedScriptsBytes,
      resourceCount: resources.length
    }
  })

  checkMetric('first contentful paint', metrics.firstContentfulPaintMs, budget.firstContentfulPaintMs)
  checkMetric('largest contentful paint', metrics.largestContentfulPaintMs, budget.largestContentfulPaintMs)
  checkMetric('cumulative layout shift', metrics.cumulativeLayoutShift, budget.cumulativeLayoutShift)
  checkMetric('total blocking time', metrics.totalBlockingTimeMs, budget.totalBlockingTimeMs)
  checkMetric('encoded resources', metrics.encodedResourcesBytes, budget.encodedResourcesBytes)
  checkMetric('encoded scripts', metrics.encodedScriptsBytes, budget.encodedScriptsBytes)
  checkMetric('resource count', metrics.resourceCount, budget.resourceCount)

  if (failures.length) throw new Error(`Performance budget failed:\n${failures.join('\n')}`)
  console.log(JSON.stringify({
    profile: 'desktop Fast 3G, cache disabled',
    metrics: {
      ...metrics,
      encodedResources: `${(metrics.encodedResourcesBytes / 1024).toFixed(1)} KiB`,
      encodedScripts: `${(metrics.encodedScriptsBytes / 1024).toFixed(1)} KiB`
    },
    budget,
    status: 'passed'
  }, null, 2))
  await context.close()
} finally {
  await browser.close()
  await stopPreview()
}
