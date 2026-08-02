import { mkdirSync, writeFileSync } from 'node:fs'
import { PNG } from 'pngjs'
import { chromium } from 'playwright'

const baseURL = process.env.BLOG_BASE_URL || 'http://127.0.0.1:5173'
const publicDir = new URL('../public/', import.meta.url).pathname
const outputs = [
  { path: `${publicDir}favicon.png`, size: 64 },
  { path: `${publicDir}apple-touch-icon.png`, size: 180 },
  { path: `${publicDir}icons/icon-192.png`, size: 192 },
  { path: `${publicDir}icons/icon-512.png`, size: 512 }
]
mkdirSync(`${publicDir}icons`, { recursive: true })
const browser = await chromium.launch({
  executablePath: '/usr/bin/google-chrome',
  args: ['--no-sandbox']
})

try {
  const context = await browser.newContext({
    baseURL,
    viewport: { width: 800, height: 600 },
    deviceScaleFactor: 2,
    colorScheme: 'light'
  })
  const page = await context.newPage()
  await page.route('**/api/auth/me', (route) => route.fulfill({
    status: 401,
    contentType: 'application/json',
    body: JSON.stringify({ message: 'Unauthenticated favicon render' })
  }))
  await page.goto('/about', { waitUntil: 'networkidle' })
  const mark = page.locator('.brand-mark')
  for (const output of outputs) {
    const cssSize = output.size / 2
    await mark.evaluate((element, dimensions) => {
      element.style.setProperty('width', `${dimensions.cssSize}px`, 'important')
      element.style.setProperty('height', `${dimensions.cssSize}px`, 'important')
      element.style.setProperty('flex-basis', `${dimensions.cssSize}px`, 'important')
      element.style.setProperty('border-width', `${Math.max(1, dimensions.cssSize / 32)}px`, 'important')
      const icon = element.querySelector('svg')
      icon.style.width = `${dimensions.glyphSize}px`
      icon.style.height = `${dimensions.glyphSize}px`
    }, { cssSize, glyphSize: cssSize * 0.68 })
    const screenshot = await mark.screenshot({ animations: 'disabled' })
    writeFileSync(output.path, cropSquare(screenshot, output.size))
  }
  await context.close()
  console.log(JSON.stringify({
    outputs: outputs.map(({ path, size }) => ({ path, dimensions: `${size}x${size}` }))
  }, null, 2))
} finally {
  await browser.close()
}

function cropSquare(screenshot, size) {
  const source = PNG.sync.read(screenshot)
  if (source.width < size || source.height < size) {
    throw new Error(`brand mark rendered at ${source.width}x${source.height}, expected at least ${size}x${size}`)
  }
  const output = new PNG({ width: size, height: size })
  const sourceX = Math.floor((source.width - size) / 2)
  const sourceY = Math.floor((source.height - size) / 2)
  for (let row = 0; row < size; row += 1) {
    const sourceStart = ((sourceY + row) * source.width + sourceX) * 4
    const targetStart = row * size * 4
    source.data.copy(output.data, targetStart, sourceStart, sourceStart + size * 4)
  }
  return PNG.sync.write(output)
}
