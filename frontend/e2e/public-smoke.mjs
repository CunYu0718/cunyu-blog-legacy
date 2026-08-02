import { chromium } from 'playwright'

const baseURL = process.env.BLOG_BASE_URL || 'https://cunyu.xyz'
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
  page.on('response', (response) => {
    const expectedFailure = response.url().endsWith('/api/auth/me') || response.url().endsWith('/api/subscriptions')
    if (response.status() >= 400 && !expectedFailure) {
      failures.push(`response: ${response.status()} ${response.url()}`)
    }
  })
}

async function assertNoOverflow(page, name) {
  const { viewport, content, offenders } = await page.evaluate(() => {
    const viewport = document.documentElement.clientWidth
    const offenders = [...document.querySelectorAll('body *')]
      .map((element) => {
        const rect = element.getBoundingClientRect()
        return {
          element: `${element.tagName.toLowerCase()}${element.id ? `#${element.id}` : ''}${[...element.classList].map((name) => `.${name}`).join('')}`,
          left: Math.round(rect.left),
          right: Math.round(rect.right),
          width: Math.round(rect.width)
        }
      })
      .filter(({ left, right }) => left < -1 || right > viewport + 1)
      .slice(0, 12)
    return { viewport, content: document.documentElement.scrollWidth, offenders }
  })
  if (content > viewport + 1) {
    failures.push(`${name}: horizontal overflow ${content} > ${viewport}; offenders=${JSON.stringify(offenders)}`)
  }
}

try {
  const desktop = await browser.newContext({ baseURL, viewport: { width: 1440, height: 1000 } })
  const page = await desktop.newPage()
  watchPage(page)

  const capabilitiesResponse = await page.request.get('/api/site/capabilities')
  if (!capabilitiesResponse.ok()) failures.push(`capabilities: ${capabilitiesResponse.status()}`)
  const capabilities = await capabilitiesResponse.json()
  if (capabilities.newsletterEnabled !== false || capabilities.commentNotificationsEnabled !== false || capabilities.commentsEnabled !== false) {
    failures.push('capabilities: production mail flags are not reflected correctly')
  }

  await page.goto('/', { waitUntil: 'networkidle' })
  await page.getByRole('heading', { name: /把踩过的坑/ }).waitFor()
  if (await page.locator('link[rel="icon"]').getAttribute('href') !== '/favicon.png') {
    failures.push('metadata: site icon is missing')
  }
  const faviconResponse = await page.request.get('/favicon.png')
  const faviconBody = faviconResponse.ok() ? await faviconResponse.body() : Buffer.alloc(0)
  if (!faviconResponse.ok() || faviconResponse.headers()['content-type'] !== 'image/png') {
    failures.push(`metadata: favicon response is invalid (${faviconResponse.status()})`)
  } else if (faviconBody.length > 20_000) {
    failures.push(`metadata: favicon is too large (${faviconBody.length} bytes)`)
  }
  if (await page.locator('link[rel="apple-touch-icon"]').getAttribute('href') !== '/apple-touch-icon.png') {
    failures.push('metadata: Apple touch icon is missing')
  }
  if (await page.locator('link[rel="manifest"]').getAttribute('href') !== '/site.webmanifest') {
    failures.push('metadata: web manifest is missing')
  }
  const manifestResponse = await page.request.get('/site.webmanifest')
  const manifest = manifestResponse.ok() ? await manifestResponse.json() : null
  if (!manifestResponse.ok() || manifest?.name !== '村雨 · 计算机学习手记' || manifest?.icons?.length !== 2) {
    failures.push(`metadata: web manifest is invalid (${manifestResponse.status()})`)
  } else {
    for (const icon of manifest.icons) {
      const iconResponse = await page.request.get(icon.src)
      const iconBody = iconResponse.ok() ? await iconResponse.body() : Buffer.alloc(0)
      if (!iconResponse.ok() || iconResponse.headers()['content-type'] !== 'image/png' || iconBody.length > 100_000) {
        failures.push(`metadata: manifest icon ${icon.src} is invalid or too large`)
      }
    }
  }
  const socialImageUrl = await page.locator('meta[property="og:image"]').getAttribute('content')
  if (!socialImageUrl?.endsWith('/og-computer-learning.jpg')) {
    failures.push('metadata: optimized social preview image is missing')
  }
  const socialImageResponse = await page.request.get('/og-computer-learning.jpg')
  const socialImageBody = socialImageResponse.ok() ? await socialImageResponse.body() : Buffer.alloc(0)
  if (!socialImageResponse.ok() || socialImageResponse.headers()['content-type'] !== 'image/jpeg') {
    failures.push(`metadata: social preview image response is invalid (${socialImageResponse.status()})`)
  } else if (socialImageBody.length > 300_000) {
    failures.push(`metadata: social preview image is too large (${socialImageBody.length} bytes)`)
  }
  await page.getByLabel('搜索文章').fill('备份')
  await page.waitForFunction(() => new URL(window.location.href).searchParams.get('q') === '备份')
  await page.getByRole('heading', { name: /备份/ }).waitFor()
  if (!new URL(page.url()).searchParams.get('q')) failures.push('search: query was not synchronized to the URL')
  await assertNoOverflow(page, 'desktop home')

  await page.getByRole('heading', { name: /备份/ }).getByRole('link').click()
  await page.locator('.post-detail .article-cover').waitFor()
  await page.waitForTimeout(50)
  if (await page.evaluate(() => document.activeElement?.id) !== 'main-content') {
    failures.push('navigation: main content did not receive focus')
  }
  if (await page.locator('.comments-section').count()) failures.push('comments: disabled section was rendered')
  const disabledCommentsResponse = await page.request.get('/api/posts/1/comments')
  if (disabledCommentsResponse.status() !== 404) failures.push(`comments: disabled endpoint returned ${disabledCommentsResponse.status()}`)
  await assertNoOverflow(page, 'desktop article')

  await page.goto('/login', { waitUntil: 'networkidle' })
  await page.getByText('当前暂未开放邮件找回，请妥善保管密码。').waitFor()
  await page.goto('/register', { waitUntil: 'networkidle' })
  await page.getByText('当前暂未开放验证邮件和密码找回，注册后请妥善保存密码。').waitFor()
  await page.goto('/forgot-password', { waitUntil: 'networkidle' })
  await page.getByText('当前暂未开放邮件找回。请使用仍保持登录的设备修改密码，或等待站点启用邮件服务。').waitFor()

  const postsResponse = await page.request.get('/api/posts?size=50')
  const posts = await postsResponse.json()
  const uploadedCover = posts.content.find((post) => post.coverImageUrl.startsWith('/api/uploads/'))?.coverImageUrl
  if (!uploadedCover) failures.push('cover: no uploaded cover was found')
  const coverResponse = await page.request.get(uploadedCover)
  if (!coverResponse.ok() || !/max-age=31536000/.test(coverResponse.headers()['cache-control'] || '')) {
    failures.push('cover: immutable cache header is missing')
  }
  const subscriptionResponse = await page.request.post('/api/subscriptions', {
    data: { email: 'public-smoke@example.test', acceptedPrivacy: true, website: '' }
  })
  if (subscriptionResponse.status() !== 503) failures.push(`newsletter: expected 503, got ${subscriptionResponse.status()}`)
  const homeResponse = await page.request.get('/')
  if ((homeResponse.headers().server || '').includes('/')) failures.push('headers: server version is exposed')
  await desktop.close()

  const mobile = await browser.newContext({ baseURL, viewport: { width: 320, height: 844 } })
  const mobilePage = await mobile.newPage()
  watchPage(mobilePage)
  await mobilePage.goto('/', { waitUntil: 'networkidle' })
  await mobilePage.getByRole('button', { name: '打开导航菜单' }).click()
  await mobilePage.getByRole('navigation').getByRole('link', { name: '关于' }).waitFor()
  await assertNoOverflow(mobilePage, 'mobile home')
  await mobile.close()

  if (failures.length) throw new Error(failures.join('\n'))
  console.log(JSON.stringify({
    pages: ['home', 'article', 'login', 'register', 'forgot-password'],
    viewports: ['1440x1000', '320x844'],
    search: 'ok',
    capabilityRendering: 'ok',
    favicon: `${faviconBody.length} bytes`,
    deviceIcons: manifest?.icons?.map(({ sizes }) => sizes) || [],
    socialPreview: `${socialImageBody.length} bytes`,
    coverCaching: 'ok',
    consoleErrors: 0,
    horizontalOverflows: 0
  }, null, 2))
} finally {
  await browser.close()
}
