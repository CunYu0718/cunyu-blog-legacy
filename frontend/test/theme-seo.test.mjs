import assert from 'node:assert/strict'
import test from 'node:test'
import { setPageSeo } from '../src/utils/seo.js'
import { applyThemePreference, resolveInitialDarkMode } from '../src/utils/theme.js'

test('saved theme wins over the operating-system preference', () => {
  const storage = { getItem: () => 'light' }
  const matchMedia = () => ({ matches: true })
  assert.equal(resolveInitialDarkMode({ storage, matchMedia }), false)

  storage.getItem = () => 'dark'
  assert.equal(resolveInitialDarkMode({ storage, matchMedia }), true)
})

test('theme preference falls back safely and still applies without storage', () => {
  const unavailableStorage = {
    getItem: () => { throw new Error('blocked') },
    setItem: () => { throw new Error('blocked') }
  }
  const root = { dataset: {} }
  assert.equal(resolveInitialDarkMode({ storage: unavailableStorage, matchMedia: () => ({ matches: true }) }), true)
  assert.doesNotThrow(() => applyThemePreference(false, { root, storage: unavailableStorage }))
  assert.equal(root.dataset.theme, 'light')
})

test('SEO metadata is created, updated, and removed consistently', () => {
  const document = createFakeDocument()
  globalThis.document = document
  globalThis.window = { location: { origin: 'https://example.test' } }

  setPageSeo({
    title: '测试文章',
    description: '用于验证元数据。',
    path: '/posts/test?preview=1',
    image: '/cover.jpg',
    imageAlt: '测试封面',
    type: 'article'
  })

  assert.equal(document.title, '测试文章 · 村雨 · 计算机学习手记')
  assert.equal(document.meta('property', 'og:url').content, 'https://example.test/posts/test?preview=1')
  assert.equal(document.meta('property', 'og:image').content, 'https://example.test/cover.jpg')
  assert.equal(document.meta('name', 'twitter:card').content, 'summary_large_image')
  assert.equal(document.link('canonical').href, 'https://example.test/posts/test?preview=1')

  setPageSeo({ title: '私密页面', path: '/private', image: '', noindex: true })
  assert.equal(document.meta('name', 'robots').content, 'noindex,nofollow')
  assert.equal(document.meta('name', 'twitter:card').content, 'summary')
  assert.equal(document.meta('property', 'og:image'), undefined)
  assert.equal(document.meta('name', 'twitter:image'), undefined)

  delete globalThis.document
  delete globalThis.window
})

function createFakeDocument() {
  const elements = []
  const head = {
    querySelector(selector) {
      const metaMatch = selector.match(/^meta\[(name|property)="([^"]+)"\]$/)
      if (metaMatch) {
        return elements.find((element) => element.tagName === 'meta' && element.attributes[metaMatch[1]] === metaMatch[2])
      }
      if (selector === 'link[rel="canonical"]') {
        return elements.find((element) => element.tagName === 'link' && element.rel === 'canonical')
      }
      return undefined
    },
    appendChild(element) {
      elements.push(element)
    }
  }

  const document = {
    title: '',
    head,
    createElement(tagName) {
      const element = {
        tagName,
        attributes: {},
        content: '',
        href: '',
        rel: '',
        setAttribute(name, value) {
          this.attributes[name] = value
        },
        remove() {
          const index = elements.indexOf(this)
          if (index >= 0) elements.splice(index, 1)
        }
      }
      return element
    },
    meta(attribute, key) {
      return head.querySelector(`meta[${attribute}="${key}"]`)
    },
    link(rel) {
      return head.querySelector(`link[rel="${rel}"]`)
    }
  }
  return document
}
