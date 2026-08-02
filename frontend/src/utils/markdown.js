import DOMPurify from 'dompurify'
import hljs from 'highlight.js/lib/common'
import { marked } from 'marked'

marked.setOptions({
  gfm: true,
  breaks: false
})

export function renderMarkdownDocument(markdown = '') {
  if (!markdown) {
    return { html: '', toc: [] }
  }
  const clean = DOMPurify.sanitize(marked.parse(markdown))
  const container = document.createElement('div')
  container.innerHTML = clean
  const usedIds = new Set()
  const toc = []

  container.querySelectorAll('h1, h2, h3, h4').forEach((heading) => {
    const level = Number(heading.tagName.slice(1))
    const base = slugify(heading.textContent) || 'section'
    let id = base
    let suffix = 2
    while (usedIds.has(id)) {
      id = `${base}-${suffix++}`
    }
    usedIds.add(id)
    heading.id = id
    toc.push({ id, text: heading.textContent, level })
  })

  container.querySelectorAll('a[href]').forEach((link) => {
    const href = link.getAttribute('href') || ''
    if (/^https?:\/\//i.test(href)) {
      link.target = '_blank'
      link.rel = 'noopener noreferrer'
    }
  })

  container.querySelectorAll('img').forEach((image) => {
    image.loading = 'lazy'
    image.decoding = 'async'
  })

  container.querySelectorAll('pre code').forEach((code) => {
    const languageClass = [...code.classList].find((name) => name.startsWith('language-'))
    const language = languageClass?.slice('language-'.length)
    const result = language && hljs.getLanguage(language)
      ? hljs.highlight(code.textContent, { language })
      : hljs.highlightAuto(code.textContent)
    code.innerHTML = result.value
    code.classList.add('hljs')
  })

  return {
    html: DOMPurify.sanitize(container.innerHTML, { ADD_ATTR: ['target', 'rel', 'loading', 'decoding'] }),
    toc
  }
}

export function renderMarkdown(markdown = '') {
  return renderMarkdownDocument(markdown).html
}

function slugify(value = '') {
  return value
    .normalize('NFKC')
    .toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, '-')
    .replace(/^-+|-+$/g, '')
}
