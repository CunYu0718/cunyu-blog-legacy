import { readdirSync, statSync } from 'node:fs'
import { join, relative } from 'node:path'

const distDir = new URL('../dist/', import.meta.url).pathname
const limits = {
  total: 900_000,
  javascript: 520_000,
  stylesheet: 60_000,
  singleJavascript: 250_000,
  singleImage: 300_000
}

const files = walk(distDir).map((path) => ({
  path,
  name: relative(distDir, path),
  bytes: statSync(path).size
}))

const totals = {
  total: sum(files),
  javascript: sum(files.filter(({ name }) => name.endsWith('.js'))),
  stylesheet: sum(files.filter(({ name }) => name.endsWith('.css')))
}

const failures = []
check('total build', totals.total, limits.total)
check('JavaScript total', totals.javascript, limits.javascript)
check('stylesheet total', totals.stylesheet, limits.stylesheet)

for (const file of files) {
  if (file.name.endsWith('.js') && file.bytes > limits.singleJavascript) {
    failures.push(`${file.name}: ${formatBytes(file.bytes)} exceeds the ${formatBytes(limits.singleJavascript)} JavaScript file budget`)
  }
  if (/\.(?:avif|gif|jpe?g|png|webp)$/i.test(file.name) && file.bytes > limits.singleImage) {
    failures.push(`${file.name}: ${formatBytes(file.bytes)} exceeds the ${formatBytes(limits.singleImage)} image budget`)
  }
  if (file.name.endsWith('.map')) failures.push(`${file.name}: production source maps must not be published`)
}

if (failures.length) throw new Error(`Build performance budget failed:\n${failures.join('\n')}`)

console.log(JSON.stringify({
  files: files.length,
  total: formatBytes(totals.total),
  javascript: formatBytes(totals.javascript),
  stylesheet: formatBytes(totals.stylesheet),
  largestFiles: [...files]
    .sort((left, right) => right.bytes - left.bytes)
    .slice(0, 5)
    .map(({ name, bytes }) => ({ name, size: formatBytes(bytes) })),
  budgets: 'passed'
}, null, 2))

function walk(directory) {
  return readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const path = join(directory, entry.name)
    return entry.isDirectory() ? walk(path) : [path]
  })
}

function sum(items) {
  return items.reduce((total, item) => total + item.bytes, 0)
}

function check(name, actual, maximum) {
  if (actual > maximum) {
    failures.push(`${name}: ${formatBytes(actual)} exceeds the ${formatBytes(maximum)} budget`)
  }
}

function formatBytes(bytes) {
  return `${(bytes / 1024).toFixed(1)} KiB`
}
