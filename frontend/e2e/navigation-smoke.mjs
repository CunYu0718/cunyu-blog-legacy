import { chromium } from 'playwright'

const baseURL = process.env.BLOG_BASE_URL || 'http://127.0.0.1:5173'
const browser = await chromium.launch({
  executablePath: '/usr/bin/google-chrome',
  args: ['--no-sandbox']
})
const failures = []
const checkedLinks = new Set()

function watchPage(page) {
  page.on('pageerror', (error) => failures.push(`page: ${error.message}`))
  page.on('console', (message) => {
    if (message.type() === 'error' && !message.text().startsWith('Failed to load resource:')) {
      failures.push(`console: ${message.text()}`)
    }
  })
}

function gridColumns(value) {
  return value.trim().split(/\s+/).filter(Boolean).length
}

async function inspectLinks(page, routeName) {
  const links = await page.locator('a[href]').evaluateAll((anchors) => anchors.map((anchor) => ({
    href: anchor.getAttribute('href'),
    target: anchor.getAttribute('target') || '',
    rel: anchor.getAttribute('rel') || '',
    name: (
      anchor.getAttribute('aria-label')
      || anchor.textContent
      || anchor.querySelector('img[alt]')?.getAttribute('alt')
      || anchor.getAttribute('title')
      || ''
    ).trim()
  })))

  for (const link of links) {
    if (!link.name) failures.push(`${routeName}: link ${link.href} has no accessible name`)
    if (link.target === '_blank') {
      const rel = new Set(link.rel.toLowerCase().split(/\s+/))
      if (!rel.has('noopener')) failures.push(`${routeName}: target=_blank link ${link.href} is missing noopener`)
    }

    const url = new URL(link.href, page.url())
    if (url.origin !== new URL(baseURL).origin) continue
    if (url.hash && url.pathname === new URL(page.url()).pathname) {
      const targetId = decodeURIComponent(url.hash.slice(1))
      const targetExists = await page.evaluate((id) => Boolean(document.getElementById(id)), targetId)
      if (!targetExists) failures.push(`${routeName}: hash link ${link.href} has no target`)
    }
    url.hash = ''
    checkedLinks.add(`${url.pathname}${url.search}`)
  }
}

async function checkVisualContracts(page, mode) {
  const metrics = await page.evaluate(() => {
    const style = (selector) => getComputedStyle(document.querySelector(selector))
    const rect = (selector) => document.querySelector(selector).getBoundingClientRect()
    const featured = document.querySelector('.featured-strip')
    return {
      heroHeight: rect('.home-hero').height,
      contentColumns: style('.content-layout').gridTemplateColumns,
      featuredColumns: featured && getComputedStyle(featured).display !== 'none'
        ? getComputedStyle(featured).gridTemplateColumns
        : '',
      postColumns: style('.post-card').gridTemplateColumns,
      headerHeight: rect('.site-header').height
    }
  })

  const expected = mode === 'desktop'
    ? { content: 2, featured: 3, post: 3, minimumHero: 760, header: 68 }
    : { content: 1, featured: 1, post: 2, minimumHero: 800, header: 62 }

  if (gridColumns(metrics.contentColumns) !== expected.content) failures.push(`${mode}: unexpected home content columns ${metrics.contentColumns}`)
  if (metrics.featuredColumns && gridColumns(metrics.featuredColumns) !== expected.featured) failures.push(`${mode}: unexpected featured columns ${metrics.featuredColumns}`)
  if (gridColumns(metrics.postColumns) !== expected.post) failures.push(`${mode}: unexpected post-card columns ${metrics.postColumns}`)
  if (metrics.heroHeight < expected.minimumHero) failures.push(`${mode}: hero is unexpectedly short (${metrics.heroHeight}px)`)
  if (Math.abs(metrics.headerHeight - expected.header) > 1) failures.push(`${mode}: header height changed to ${metrics.headerHeight}px`)
}

try {
  const desktop = await browser.newContext({ baseURL, viewport: { width: 1440, height: 1000 } })
  const page = await desktop.newPage()
  watchPage(page)

  const postsResponse = await page.request.get('/api/posts?size=1')
  if (!postsResponse.ok()) throw new Error(`unable to load an article fixture: ${postsResponse.status()}`)
  const posts = await postsResponse.json()
  const article = posts.content?.[0]
  if (!article?.slug) throw new Error('unable to find an article fixture')

  const categoriesResponse = await page.request.get('/api/posts/categories')
  const tagsResponse = await page.request.get('/api/posts/tags')
  const periodsResponse = await page.request.get('/api/posts/archives')
  const categories = categoriesResponse.ok() ? await categoriesResponse.json() : []
  const tags = tagsResponse.ok() ? await tagsResponse.json() : []
  const periods = periodsResponse.ok() ? await periodsResponse.json() : []
  const routes = [
    ['home', '/'],
    ['article', `/posts/${encodeURIComponent(article.slug)}`],
    ['archives', '/archives'],
    ['author archive', `/authors/${encodeURIComponent(article.author)}`],
    ['about', '/about'],
    ['privacy', '/privacy'],
    ['login', '/login'],
    ['register', '/register'],
    ['forgot password', '/forgot-password'],
    ['not found', '/navigation-check-not-found']
  ]
  if (categories[0]) routes.push(['category archive', `/categories/${encodeURIComponent(categories[0])}`])
  if (tags[0]) routes.push(['tag archive', `/tags/${encodeURIComponent(tags[0])}`])
  if (periods[0]) routes.push(['month archive', `/archives/${periods[0].year}/${periods[0].month}`])

  for (const [name, path] of routes) {
    await page.goto(path, { waitUntil: 'networkidle' })
    await inspectLinks(page, name)
  }

  for (const href of checkedLinks) {
    const response = await page.request.get(href)
    if (!response.ok()) failures.push(`internal link ${href} returned ${response.status()}`)
  }

  await page.goto('/', { waitUntil: 'networkidle' })
  await checkVisualContracts(page, 'desktop')
  await page.keyboard.press('Tab')
  if (!await page.locator('.skip-link').evaluate((element) => element === document.activeElement)) {
    failures.push('keyboard: skip link is not the first focusable control')
  }
  await page.keyboard.press('Enter')
  await page.waitForTimeout(50)
  if (await page.evaluate(() => document.activeElement?.id) !== 'main-content') {
    failures.push('keyboard: skip link did not focus the main content')
  }

  await desktop.close()

  const mobile = await browser.newContext({ baseURL, viewport: { width: 320, height: 844 } })
  const mobilePage = await mobile.newPage()
  watchPage(mobilePage)
  await mobilePage.goto('/', { waitUntil: 'networkidle' })
  await checkVisualContracts(mobilePage, 'mobile')
  const menuButton = mobilePage.locator('button[aria-controls="public-navigation"]')
  await menuButton.focus()
  await mobilePage.keyboard.press('Enter')
  if (await menuButton.getAttribute('aria-expanded') !== 'true') failures.push('keyboard: mobile menu did not open with Enter')
  await mobilePage.keyboard.press('Tab')
  await mobilePage.keyboard.press('Escape')
  if (await menuButton.getAttribute('aria-expanded') !== 'false') failures.push('keyboard: mobile menu did not close with Escape')
  if (!await menuButton.evaluate((element) => element === document.activeElement)) failures.push('keyboard: focus did not return to the mobile menu button')
  await mobile.close()

  const reducedMotion = await browser.newContext({
    baseURL,
    viewport: { width: 1280, height: 900 },
    reducedMotion: 'reduce'
  })
  const reducedPage = await reducedMotion.newPage()
  await reducedPage.goto('/', { waitUntil: 'networkidle' })
  const motion = await reducedPage.locator('.post-card-cover img').first().evaluate((element) => ({
    scrollBehavior: getComputedStyle(document.documentElement).scrollBehavior,
    transitionDuration: getComputedStyle(element).transitionDuration
  }))
  if (motion.scrollBehavior !== 'auto') failures.push(`reduced motion: scroll behavior is ${motion.scrollBehavior}`)
  if (Number.parseFloat(motion.transitionDuration) > 0.001) failures.push(`reduced motion: transition duration is ${motion.transitionDuration}`)
  await reducedMotion.close()

  if (failures.length) throw new Error(failures.join('\n'))

  console.log(JSON.stringify({
    routes: routes.map(([name]) => name),
    internalLinks: checkedLinks.size,
    visualContracts: ['desktop home', 'mobile home'],
    keyboard: ['skip link', 'mobile menu Enter/Escape and focus return'],
    reducedMotion: 'checked',
    failures: 0
  }, null, 2))
} finally {
  await browser.close()
}
