<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ArrowLeft, ArrowRight, Bookmark, Check, Clock3, Copy, Edit3, Eye, Heart, Printer, Share2, Trash2, ZoomOut } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { deletePost, getPost, getPostEngagement, setPostBookmarked, setPostLiked } from '../api/posts'
import { canWrite, isAuthenticated } from '../stores/auth'
import { renderMarkdownDocument } from '../utils/markdown'
import { getReadingHistory, saveReadingProgress } from '../utils/readingHistory'
import { setPageSeo } from '../utils/seo'

const props = defineProps({ id: { type: String, required: true } })
const router = useRouter()
const post = ref(null)
const loading = ref(true)
const error = ref('')
const shareMessage = ref('')
const interactionError = ref('')
const engagement = ref({ likeCount: 0, liked: false, bookmarked: false })
const renderedDocument = computed(() => renderMarkdownDocument(post.value?.content || ''))
const readingProgress = ref(0)
const zoomedImage = ref(null)
const lightbox = ref(null)
const lightboxCloseButton = ref(null)
let loadSequence = 0
let lastImageTrigger = null
let previousBodyOverflow = null
let progressSaveTimer

watch(() => props.id, loadPost, { immediate: true })
onMounted(() => {
  window.addEventListener('scroll', updateReadingProgress, { passive: true })
})
onBeforeUnmount(() => {
  window.removeEventListener('scroll', updateReadingProgress)
  window.clearTimeout(progressSaveTimer)
  persistReadingProgress()
  restoreDocumentAfterLightbox()
})

async function loadPost() {
  const sequence = ++loadSequence
  loading.value = true
  error.value = ''
  interactionError.value = ''
  restoreDocumentAfterLightbox()
  zoomedImage.value = null
  engagement.value = { likeCount: 0, liked: false, bookmarked: false }
  try {
    const detail = await getPost(props.id)
    if (sequence !== loadSequence) return
    post.value = detail
    setPageSeo({
      title: detail.title,
      description: detail.summary,
      path: `/posts/${encodeURIComponent(detail.slug || detail.id)}`,
      image: detail.coverImageUrl || '',
      imageAlt: detail.title,
      type: 'article'
    })
    loading.value = false
    await nextTick()
    enhanceArticle()
    updateReadingProgress()
    resumeReadingPosition(detail)
    loadEngagement(detail.id, sequence)
  } catch (err) {
    if (sequence !== loadSequence) return
    error.value = err.message
    setPageSeo({ title: '文章不存在', noindex: true, path: window.location.pathname })
  } finally {
    if (sequence === loadSequence) loading.value = false
  }
}

async function loadEngagement(postId, sequence) {
  const engagementResult = await Promise.resolve(getPostEngagement(postId))
    .then((value) => ({ status: 'fulfilled', value }))
    .catch((reason) => ({ status: 'rejected', reason }))
  if (sequence !== loadSequence) return
  if (engagementResult.status === 'fulfilled') {
    engagement.value = engagementResult.value
    interactionError.value = ''
  } else {
    interactionError.value = '互动状态暂时无法加载，文章阅读不受影响。'
  }
}

function enhanceArticle() {
  document.querySelectorAll('.markdown-body pre').forEach((block) => {
    if (block.querySelector('.code-copy-button')) return
    const button = document.createElement('button')
    button.type = 'button'
    button.className = 'code-copy-button'
    button.textContent = '复制'
    button.setAttribute('aria-label', '复制代码')
    block.appendChild(button)
  })
  document.querySelectorAll('.markdown-body img').forEach((image) => {
    image.tabIndex = 0
    image.setAttribute('role', 'button')
    image.setAttribute('aria-label', `查看大图：${image.alt || '文章图片'}`)
  })
}

async function handleContentClick(event) {
  const copyButton = event.target.closest('.code-copy-button')
  if (copyButton) {
    try {
      await navigator.clipboard.writeText(copyButton.closest('pre')?.querySelector('code')?.textContent || '')
      copyButton.textContent = '已复制'
      window.setTimeout(() => { copyButton.textContent = '复制' }, 1500)
    } catch {
      copyButton.textContent = '复制失败'
    }
    return
  }
  const image = event.target.closest('.markdown-body img')
  if (image) openImage(image)
}

function handleContentKeydown(event) {
  const image = event.target.closest('.markdown-body img')
  if (!image || !['Enter', ' '].includes(event.key)) return
  event.preventDefault()
  openImage(image)
}

async function openImage(image) {
  lastImageTrigger = image
  zoomedImage.value = {
    src: image.currentSrc || image.src,
    alt: image.alt || '文章图片'
  }
  previousBodyOverflow = document.body.style.overflow
  document.body.style.overflow = 'hidden'
  await nextTick()
  lightboxCloseButton.value?.focus()
}

async function closeImage() {
  zoomedImage.value = null
  restoreDocumentAfterLightbox()
  await nextTick()
  if (lastImageTrigger?.isConnected) lastImageTrigger.focus()
  lastImageTrigger = null
}

function handleLightboxKeydown(event) {
  if (event.key === 'Escape') {
    event.preventDefault()
    closeImage()
    return
  }
  if (event.key === 'Tab') {
    event.preventDefault()
    lightboxCloseButton.value?.focus()
  }
}

function restoreDocumentAfterLightbox() {
  if (previousBodyOverflow === null) return
  document.body.style.overflow = previousBodyOverflow
  previousBodyOverflow = null
}

function updateReadingProgress() {
  const article = document.querySelector('.post-detail')
  if (!article) {
    readingProgress.value = 0
    return
  }
  const start = article.offsetTop
  const distance = Math.max(1, article.offsetHeight - window.innerHeight)
  readingProgress.value = Math.min(100, Math.max(0, ((window.scrollY - start) / distance) * 100))
  window.clearTimeout(progressSaveTimer)
  progressSaveTimer = window.setTimeout(persistReadingProgress, 800)
}

function persistReadingProgress() {
  if (!post.value) return
  saveReadingProgress({
    path: postPath(post.value),
    title: post.value.title,
    category: post.value.category
  }, readingProgress.value)
}

function resumeReadingPosition(detail) {
  if (router.currentRoute.value.query.resume !== '1') return
  const saved = getReadingHistory().find((entry) => entry.path === postPath(detail))
  if (!saved || saved.progress < 5 || saved.progress >= 95) return
  window.requestAnimationFrame(() => {
    const article = document.querySelector('.post-detail')
    if (!article) return
    const distance = Math.max(1, article.offsetHeight - window.innerHeight)
    window.scrollTo({ top: article.offsetTop + distance * saved.progress / 100, behavior: 'smooth' })
  })
}

async function handleDelete() {
  if (!window.confirm('确定将这篇文章移入回收站吗？')) return
  try {
    await deletePost(post.value.id)
    router.push('/')
  } catch (err) {
    error.value = err.message
  }
}

function requireLogin() {
  if (isAuthenticated.value) return true
  router.push({ name: 'login', query: { redirect: router.currentRoute.value.fullPath } })
  return false
}

async function toggleLike() {
  if (!requireLogin()) return
  interactionError.value = ''
  try {
    engagement.value = await setPostLiked(post.value.id, !engagement.value.liked)
  } catch (err) {
    interactionError.value = err.message
  }
}

async function toggleBookmark() {
  if (!requireLogin()) return
  interactionError.value = ''
  try {
    engagement.value = await setPostBookmarked(post.value.id, !engagement.value.bookmarked)
  } catch (err) {
    interactionError.value = err.message
  }
}

async function sharePost() {
  const data = { title: post.value.title, text: post.value.summary, url: postUrl() }
  try {
    if (navigator.share) {
      await navigator.share(data)
      shareMessage.value = '已打开分享面板'
    } else {
      await copyPostLink()
    }
  } catch (err) {
    if (err.name !== 'AbortError') shareMessage.value = '分享失败，请复制浏览器地址'
  }
}

async function copyPostLink() {
  try {
    await navigator.clipboard.writeText(postUrl())
    shareMessage.value = '文章链接已复制'
  } catch {
    shareMessage.value = '复制失败，请复制浏览器地址'
  }
}

function printPost() {
  shareMessage.value = '正在打开打印预览'
  window.print()
}

function postUrl() {
  return new URL(postPath(post.value), window.location.origin).href
}

function postPath(value) {
  return `/posts/${encodeURIComponent(value.slug || value.id)}`
}

function formatDate(value) {
  return new Date(value).toLocaleString('zh-CN', { year: 'numeric', month: 'long', day: 'numeric', hour: '2-digit', minute: '2-digit' })
}

function splitTags(value) {
  return value ? value.split(/[,，]/).map((tag) => tag.trim()).filter(Boolean) : []
}

</script>

<template>
  <section v-if="loading" class="state" aria-live="polite">正在加载文章...</section>
  <section v-else-if="error" class="state error" role="alert">
    {{ error }}
    <RouterLink class="ghost-link" to="/">返回文章首页</RouterLink>
  </section>

  <article v-else class="post-detail">
    <div class="reading-progress" aria-hidden="true"><span :style="{ width: `${readingProgress}%` }"></span></div>
    <header class="article-header">
      <RouterLink class="back-link" to="/"><ArrowLeft :size="17" />返回文章</RouterLink>
      <p class="meta">
        <span><RouterLink class="author-link" :to="{ name: 'author-archive', params: { name: post.author } }">{{ post.author }}</RouterLink> · {{ formatDate(post.publishedAt || post.createdAt) }}</span>
        <span><Clock3 :size="15" />{{ post.readingMinutes || 1 }} 分钟</span>
        <span><Eye :size="15" />{{ post.viewCount || 0 }} 次阅读</span>
      </p>
      <h1>{{ post.title }}</h1>
      <p class="summary">{{ post.summary }}</p>
      <div class="tag-row"><RouterLink v-if="post.category" class="category-pill" :to="{ name: 'category-archive', params: { name: post.category } }">{{ post.category }}</RouterLink><span v-else class="category-pill">Notes</span><RouterLink v-for="tag in splitTags(post.tags)" :key="tag" :to="{ name: 'tag-archive', params: { name: tag } }">#{{ tag }}</RouterLink></div>
    </header>

    <img v-if="post.coverImageUrl" class="article-cover" :src="post.coverImageUrl" :alt="post.title" decoding="async" />

    <div class="article-layout">
      <div class="content markdown-body" v-html="renderedDocument.html" @click="handleContentClick" @keydown="handleContentKeydown"></div>
      <aside v-if="renderedDocument.toc.length" class="article-toc" aria-label="文章目录">
        <strong>目录</strong>
        <a v-for="item in renderedDocument.toc" :key="item.id" :href="`#${item.id}`" :class="`toc-level-${item.level}`">{{ item.text }}</a>
      </aside>
    </div>

    <footer class="actions article-actions">
      <button type="button" class="plain-button interaction-button" :class="{ active: engagement.liked }" :aria-pressed="engagement.liked" @click="toggleLike"><Heart :size="16" :fill="engagement.liked ? 'currentColor' : 'none'" />{{ engagement.likeCount }} 喜欢</button>
      <button type="button" class="plain-button interaction-button" :class="{ active: engagement.bookmarked }" :aria-pressed="engagement.bookmarked" @click="toggleBookmark"><Bookmark :size="16" :fill="engagement.bookmarked ? 'currentColor' : 'none'" />{{ engagement.bookmarked ? '已收藏' : '收藏' }}</button>
      <button type="button" class="plain-button" @click="sharePost"><Share2 :size="16" />分享文章</button>
      <button type="button" class="plain-button" @click="copyPostLink"><Copy :size="16" />复制链接</button>
      <button type="button" class="plain-button" @click="printPost"><Printer :size="16" />打印阅读</button>
      <span v-if="shareMessage" class="action-message" aria-live="polite"><Check :size="14" />{{ shareMessage }}</span>
      <span v-if="interactionError" class="form-error" role="status">{{ interactionError }}</span>
      <RouterLink v-if="canWrite" :to="`/admin/posts/${post.id}/edit`"><Edit3 :size="16" />编辑</RouterLink>
      <button v-if="canWrite" type="button" class="danger-button" @click="handleDelete"><Trash2 :size="16" />移入回收站</button>
    </footer>

    <nav v-if="post.previous || post.next" class="article-navigation" aria-label="相邻文章">
      <RouterLink v-if="post.previous" :to="postPath(post.previous)"><ArrowLeft :size="17" /><span><small>上一篇</small><strong>{{ post.previous.title }}</strong></span></RouterLink>
      <RouterLink v-if="post.next" :to="postPath(post.next)"><span><small>下一篇</small><strong>{{ post.next.title }}</strong></span><ArrowRight :size="17" /></RouterLink>
    </nav>

    <section v-if="post.related?.length" class="related-posts">
      <h2>相关文章</h2>
      <div><RouterLink v-for="item in post.related" :key="item.id" :to="postPath(item)"><span>{{ item.category }}</span><strong>{{ item.title }}</strong><ArrowRight :size="16" /></RouterLink></div>
    </section>

    <section class="article-subscription" aria-labelledby="article-subscription-title">
      <div><p>Follow the next note</p><h2 id="article-subscription-title">继续跟进下一篇学习记录</h2><span>本站不收集新订阅邮箱，RSS 会单向同步全部文章。</span></div>
      <a href="/rss.xml" target="_blank" rel="alternate noopener noreferrer">通过 RSS 持续阅读</a>
    </section>

  </article>

  <div
    v-if="zoomedImage"
    ref="lightbox"
    class="image-lightbox"
    role="dialog"
    aria-modal="true"
    :aria-label="`图片预览：${zoomedImage.alt}`"
    tabindex="-1"
    @click.self="closeImage"
    @keydown="handleLightboxKeydown"
  >
    <img :src="zoomedImage.src" :alt="zoomedImage.alt" />
    <button ref="lightboxCloseButton" type="button" aria-label="关闭图片预览" @click="closeImage"><ZoomOut :size="19" />关闭预览</button>
  </div>
</template>
