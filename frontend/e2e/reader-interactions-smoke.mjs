import { auditPage } from './accessibility.mjs'
import { launchTestBrowser } from './browser.mjs'

const baseURL = process.env.BLOG_BASE_URL || 'http://127.0.0.1:5173'
const { browserName, browser } = await launchTestBrowser()
const failures = []

const article = {
  id: 301,
  slug: 'reader-lightbox-fixture',
  title: '阅读器键盘交互回归',
  summary: '用于验证图片预览的焦点、滚动锁定和关闭行为。',
  content: '## 图片预览\n\n![雨夜写作场景](/images/hero-anime-blue.jpg)\n\n```js\nconsole.log("reader fixture")\n```',
  author: '村雨',
  category: '测试',
  tags: '键盘,无障碍',
  coverImageUrl: '',
  readingMinutes: 2,
  viewCount: 1,
  publishedAt: '2026-07-20T08:00:00+08:00',
  previous: null,
  next: null,
  related: []
}

const pagedComments = [
  {
    id: 901,
    parentId: null,
    authorName: '读者甲',
    registeredUser: false,
    pinned: true,
    content: '第一条分页评论',
    createdAt: '2026-07-21T08:00:00+08:00'
  },
  {
    id: 902,
    parentId: 901,
    authorName: '读者乙',
    registeredUser: true,
    content: '第二页回复',
    createdAt: '2026-07-21T09:00:00+08:00'
  }
]
let secondCommentPageAttempts = 0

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
    const requestUrl = new URL(route.request().url())
    const path = requestUrl.pathname
    if (path === '/api/auth/me') return json(route, 401, { message: 'Unauthenticated reader fixture' })
    if (path === '/api/site/capabilities') {
      return json(route, 200, { accountEmailEnabled: false, newsletterEnabled: false, commentNotificationsEnabled: false })
    }
    if (path === `/api/posts/${article.slug}`) return json(route, 200, article)
    if (path === `/api/posts/${article.id}/comments`) {
      const pageNumber = Number(requestUrl.searchParams.get('page') || 0)
      if (pageNumber > 0 && secondCommentPageAttempts++ === 0) {
        return json(route, 503, { message: '分页评论临时不可用' })
      }
      return json(route, 200, {
        content: pageNumber === 0 ? [pagedComments[0]] : [pagedComments[1]],
        page: pageNumber,
        size: 20,
        totalElements: 21,
        totalPages: 2,
        first: pageNumber === 0,
        last: pageNumber > 0
      })
    }
    if (path === `/api/posts/${article.id}/engagement`) {
      return json(route, 200, { likeCount: 0, liked: false, bookmarked: false })
    }
    return json(route, 404, { message: `Missing reader fixture for ${path}` })
  })
}

try {
  const context = await browser.newContext({ baseURL, viewport: { width: 1280, height: 900 } })
  const page = await context.newPage()
  await installFixtures(page)
  await page.goto(`/posts/${article.slug}`, { waitUntil: 'networkidle' })

  await page.getByText('第一条分页评论').waitFor()
  await page.getByText('作者置顶').waitFor()
  await page.getByRole('button', { name: '加载更多评论' }).click()
  await page.getByText('更多评论暂时无法加载，请稍后重试。').waitFor()
  await page.getByRole('button', { name: '重试' }).click()
  await page.getByText('第二页回复').waitFor()
  await page.getByText('回复 读者甲').waitFor()
  if (await page.getByRole('button', { name: '加载更多评论' }).count()) {
    failures.push('comments: load-more button remained after the last page')
  }

  const image = page.getByRole('button', { name: '查看大图：雨夜写作场景' })
  await image.waitFor()
  await image.focus()
  await page.keyboard.press('Enter')

  const dialog = page.getByRole('dialog', { name: '图片预览：雨夜写作场景' })
  const closeButton = page.getByRole('button', { name: '关闭图片预览' })
  await dialog.waitFor()
  if (!await closeButton.evaluate((element) => element === document.activeElement)) {
    failures.push('lightbox: close button did not receive initial focus')
  }
  if (await page.evaluate(() => document.body.style.overflow) !== 'hidden') {
    failures.push('lightbox: background scrolling was not locked')
  }

  await page.keyboard.press('Tab')
  await page.keyboard.press('Shift+Tab')
  if (!await closeButton.evaluate((element) => element === document.activeElement)) {
    failures.push('lightbox: focus escaped the modal dialog')
  }
  const accessibilityIssue = await auditPage(page, `${browserName} reader lightbox`)
  if (accessibilityIssue) failures.push(accessibilityIssue)

  await page.keyboard.press('Escape')
  await dialog.waitFor({ state: 'hidden' })
  if (!await image.evaluate((element) => element === document.activeElement)) {
    failures.push('lightbox: focus did not return to the source image')
  }
  if (await page.evaluate(() => document.body.style.overflow) !== '') {
    failures.push('lightbox: background scrolling was not restored')
  }

  await image.focus()
  await page.keyboard.press('Space')
  await dialog.waitFor()
  await closeButton.click()
  await dialog.waitFor({ state: 'hidden' })

  if (failures.length) throw new Error(failures.join('\n'))
  console.log(JSON.stringify({
    browser: browserName,
    imageKeyboardActivation: ['Enter', 'Space'],
    focusTrap: 'checked',
    focusReturn: 'checked',
    scrollLock: 'checked',
    commentPagination: 'load-more retry preserved parent and reply across pages',
    accessibilityViolations: 0,
    consoleErrors: 0
  }, null, 2))
  await context.close()
} finally {
  await browser.close()
}
