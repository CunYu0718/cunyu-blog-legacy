const DEFAULT_DESCRIPTION = '记录代码、生活与灵感，在雨声里整理每一次思考。'

export function setPageSeo({
  title = '村雨博客',
  description = DEFAULT_DESCRIPTION,
  path = '/',
  image = '/og.jpg',
  imageAlt = '村雨博客：代码、生活与笔记',
  type = 'website',
  noindex = false
} = {}) {
  document.title = title === '村雨博客' ? title : `${title} · 村雨博客`
  const canonical = new URL(path, window.location.origin).href
  const imageUrl = image ? new URL(image, window.location.origin).href : ''
  setMeta('name', 'description', description)
  setMeta('name', 'robots', noindex ? 'noindex,nofollow' : 'index,follow')
  setMeta('property', 'og:type', type)
  setMeta('property', 'og:site_name', '村雨博客')
  setMeta('property', 'og:title', title)
  setMeta('property', 'og:description', description)
  setMeta('property', 'og:url', canonical)
  setMeta('property', 'og:image', imageUrl)
  setMeta('property', 'og:image:alt', imageUrl ? imageAlt : '')
  setMeta('name', 'twitter:card', imageUrl ? 'summary_large_image' : 'summary')
  setMeta('name', 'twitter:title', title)
  setMeta('name', 'twitter:description', description)
  setMeta('name', 'twitter:image', imageUrl)
  setMeta('name', 'twitter:image:alt', imageUrl ? imageAlt : '')
  let link = document.head.querySelector('link[rel="canonical"]')
  if (!link) {
    link = document.createElement('link')
    link.rel = 'canonical'
    document.head.appendChild(link)
  }
  link.href = canonical
}

function setMeta(attribute, key, content) {
  let element = document.head.querySelector(`meta[${attribute}="${key}"]`)
  if (!content) {
    element?.remove()
    return
  }
  if (!element) {
    element = document.createElement('meta')
    element.setAttribute(attribute, key)
    document.head.appendChild(element)
  }
  element.content = content
}
