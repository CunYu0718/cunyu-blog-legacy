const SITE_NAME = '村雨 · 计算机学习手记'
const DEFAULT_DESCRIPTION = '记录 Linux、编程、网络排障与服务部署中的真实问题、实践过程和可复用经验。'

export function setPageSeo({
  title = SITE_NAME,
  description = DEFAULT_DESCRIPTION,
  path = '/',
  image = '/og-computer-learning.jpg',
  imageAlt = '村雨计算机学习手记：把折腾过的电脑写成可复用的经验',
  type = 'website',
  noindex = false
} = {}) {
  document.title = title === SITE_NAME ? title : `${title} · ${SITE_NAME}`
  const canonical = new URL(path, window.location.origin).href
  const imageUrl = image ? new URL(image, window.location.origin).href : ''
  setMeta('name', 'description', description)
  setMeta('name', 'robots', noindex ? 'noindex,nofollow' : 'index,follow')
  setMeta('property', 'og:type', type)
  setMeta('property', 'og:site_name', SITE_NAME)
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
