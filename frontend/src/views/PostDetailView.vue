<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ArrowLeft, ArrowRight, Bookmark, Check, Clock3, Copy, Edit3, Eye, Heart, LoaderCircle, Pin, Printer, Reply, Send, Share2, Trash2, X, ZoomOut } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { createPostComment, listPostComments } from '../api/comments'
import { deletePost, getPost, getPostEngagement, setPostBookmarked, setPostLiked } from '../api/posts'
import { getSiteCapabilities } from '../api/site'
import { subscribeToNewsletter } from '../api/subscriptions'
import { authState, canWrite, isAuthenticated } from '../stores/auth'
import { renderMarkdownDocument } from '../utils/markdown'
import { getReadingHistory, saveReadingProgress } from '../utils/readingHistory'
import { setPageSeo } from '../utils/seo'

const props = defineProps({ id: { type: String, required: true } })
const router = useRouter()
const post = ref(null)
const comments = ref([])
const commentPage = ref(null)
const loading = ref(true)
const commentsLoading = ref(false)
const commentsLoadingMore = ref(false)
const error = ref('')
const commentLoadError = ref('')
const commentLoadMoreError = ref('')
const commentError = ref('')
const commentMessage = ref('')
const shareMessage = ref('')
const interactionError = ref('')
const engagement = ref({ likeCount: 0, liked: false, bookmarked: false })
const submittingComment = ref(false)
const replyingTo = ref(null)
const commentForm = ref({ authorName: '', email: '', notifyReplies: false, content: '', parentId: null, website: '' })
const renderedDocument = computed(() => renderMarkdownDocument(post.value?.content || ''))
const hasMoreComments = computed(() => commentPage.value && !commentPage.value.last)
const readingProgress = ref(0)
const zoomedImage = ref(null)
const lightbox = ref(null)
const lightboxCloseButton = ref(null)
const capabilities = ref({ commentNotificationsEnabled: false, newsletterEnabled: false })
const subscriptionEmail = ref('')
const subscriptionConsent = ref(false)
const subscriptionLoading = ref(false)
const subscriptionMessage = ref('')
const subscriptionError = ref('')
let loadSequence = 0
let lastImageTrigger = null
let previousBodyOverflow = null
let progressSaveTimer

watch(() => props.id, loadPost, { immediate: true })
onMounted(() => {
  window.addEventListener('scroll', updateReadingProgress, { passive: true })
  loadCapabilities()
})
onBeforeUnmount(() => {
  window.removeEventListener('scroll', updateReadingProgress)
  window.clearTimeout(progressSaveTimer)
  persistReadingProgress()
  restoreDocumentAfterLightbox()
})

async function loadCapabilities() {
  try {
    capabilities.value = await getSiteCapabilities()
  } catch {
    // Hiding unavailable email fields is the privacy-safe fallback.
  }
}

async function loadPost() {
  const sequence = ++loadSequence
  loading.value = true
  error.value = ''
  commentLoadError.value = ''
  commentLoadMoreError.value = ''
  interactionError.value = ''
  comments.value = []
  commentPage.value = null
  commentsLoadingMore.value = false
  restoreDocumentAfterLightbox()
  zoomedImage.value = null
  engagement.value = { likeCount: 0, liked: false, bookmarked: false }
  try {
    const detail = await getPost(props.id)
    if (sequence !== loadSequence) return
    post.value = detail
    resetCommentForm()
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
    loadSupplemental(detail.id, sequence)
  } catch (err) {
    if (sequence !== loadSequence) return
    error.value = err.message
    setPageSeo({ title: '文章不存在', noindex: true, path: window.location.pathname })
  } finally {
    if (sequence === loadSequence) loading.value = false
  }
}

async function loadSupplemental(postId, sequence) {
  commentsLoading.value = true
  commentLoadError.value = ''
  const [commentResult, engagementResult] = await Promise.allSettled([
    listPostComments(postId, { page: 0, size: 20 }),
    getPostEngagement(postId)
  ])
  if (sequence !== loadSequence) return
  if (commentResult.status === 'fulfilled') {
    comments.value = commentResult.value.content
    commentPage.value = commentResult.value
  } else {
    commentLoadError.value = '评论暂时无法加载，请稍后重试。'
  }
  if (engagementResult.status === 'fulfilled') {
    engagement.value = engagementResult.value
    interactionError.value = ''
  } else {
    interactionError.value = '互动状态暂时无法加载，文章阅读不受影响。'
  }
  commentsLoading.value = false
}

async function loadMoreComments() {
  if (!hasMoreComments.value || commentsLoadingMore.value) return
  const sequence = loadSequence
  commentsLoadingMore.value = true
  commentLoadMoreError.value = ''
  try {
    const result = await listPostComments(post.value.id, {
      page: commentPage.value.page + 1,
      size: 20
    })
    if (sequence !== loadSequence) return
    const knownIds = new Set(comments.value.map((comment) => comment.id))
    comments.value = [...comments.value, ...result.content.filter((comment) => !knownIds.has(comment.id))]
    commentPage.value = result
  } catch {
    if (sequence === loadSequence) {
      commentLoadMoreError.value = '更多评论暂时无法加载，请稍后重试。'
    }
  } finally {
    if (sequence === loadSequence) commentsLoadingMore.value = false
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

async function subscribe() {
  subscriptionLoading.value = true
  subscriptionError.value = ''
  subscriptionMessage.value = ''
  try {
    if (!subscriptionConsent.value) throw new Error('请先同意隐私说明')
    await subscribeToNewsletter(subscriptionEmail.value)
    subscriptionMessage.value = '请查看邮箱并点击确认链接。'
    subscriptionEmail.value = ''
    subscriptionConsent.value = false
  } catch (err) {
    subscriptionError.value = err.message
  } finally {
    subscriptionLoading.value = false
  }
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

function replyTo(comment) {
  replyingTo.value = comment
  commentForm.value.parentId = comment.id
  document.querySelector('.comment-form textarea')?.focus()
}

function cancelReply() {
  replyingTo.value = null
  commentForm.value.parentId = null
}

async function submitComment() {
  submittingComment.value = true
  commentError.value = ''
  commentMessage.value = ''
  try {
    await createPostComment(post.value.id, commentForm.value)
    resetCommentForm()
    replyingTo.value = null
    commentMessage.value = '评论已提交，审核通过后会显示。'
  } catch (err) {
    commentError.value = err.message
  } finally {
    submittingComment.value = false
  }
}

function resetCommentForm() {
  commentForm.value = {
    authorName: authState.user?.displayName || '',
    email: authState.user?.email || '',
    notifyReplies: false,
    content: '',
    parentId: null,
    website: ''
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

function parentAuthor(comment) {
  if (!comment.parentId) return ''
  return comments.value.find((item) => item.id === comment.parentId)?.authorName || ''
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
      <div><p>Follow the next note</p><h2 id="article-subscription-title">喜欢这篇文章？订阅下一篇</h2><span>只发送新文章通知，也可以随时退订。</span></div>
      <form v-if="capabilities.newsletterEnabled" class="subscription-form" @submit.prevent="subscribe">
        <label>邮箱<input v-model.trim="subscriptionEmail" type="email" required maxlength="120" autocomplete="email" placeholder="you@example.com" /></label>
        <label class="checkbox-line"><input v-model="subscriptionConsent" type="checkbox" required /><span>同意按<RouterLink to="/privacy">隐私说明</RouterLink>接收通知</span></label>
        <p v-if="subscriptionError" class="form-error" role="alert">{{ subscriptionError }}</p>
        <p v-if="subscriptionMessage" class="success-message" aria-live="polite">{{ subscriptionMessage }}</p>
        <button type="submit" :disabled="subscriptionLoading">{{ subscriptionLoading ? '提交中...' : '邮件订阅' }}</button>
      </form>
      <a v-else href="/rss.xml" target="_blank" rel="alternate noopener noreferrer">通过 RSS 持续阅读</a>
    </section>

    <section class="comments-section">
      <h2>评论</h2>
      <div v-if="commentsLoading" class="empty-state" aria-live="polite">正在加载评论...</div>
      <div v-else-if="commentLoadError" class="state error" role="alert">
        <span>{{ commentLoadError }}</span>
        <button type="button" class="plain-button" @click="loadSupplemental(post.id, loadSequence)">重试</button>
      </div>
      <div v-else-if="comments.length === 0" class="empty-state">还没有已通过的评论。</div>
      <article v-for="comment in comments" :key="comment.id" class="comment-item" :class="{ 'is-reply': comment.parentId, 'is-pinned': comment.pinned }">
        <strong>{{ comment.authorName }}<small v-if="comment.registeredUser" class="member-badge">注册用户</small><small v-if="comment.pinned" class="pinned-label"><Pin :size="12" />作者置顶</small><small v-if="parentAuthor(comment)"> 回复 {{ parentAuthor(comment) }}</small></strong>
        <span>{{ formatDate(comment.createdAt) }}</span>
        <p>{{ comment.content }}</p>
        <button type="button" class="text-button" @click="replyTo(comment)"><Reply :size="14" />回复</button>
      </article>
      <button v-if="hasMoreComments" type="button" class="load-more" :disabled="commentsLoadingMore" @click="loadMoreComments">
        <LoaderCircle v-if="commentsLoadingMore" :size="17" class="spin" />{{ commentsLoadingMore ? '正在加载...' : '加载更多评论' }}
      </button>
      <p v-if="commentLoadMoreError" class="inline-load-error" role="alert">
        {{ commentLoadMoreError }}
        <button type="button" class="text-button" @click="loadMoreComments">重试</button>
      </p>

      <form class="comment-form" @submit.prevent="submitComment">
        <div v-if="replyingTo" class="replying-banner"><span><Reply :size="14" />回复 {{ replyingTo.authorName }}</span><button type="button" aria-label="取消回复" @click="cancelReply"><X :size="15" /></button></div>
        <p v-if="isAuthenticated" class="comment-identity">将以 <strong>{{ authState.user.displayName }}</strong> 的账号身份发表评论，邮箱不会公开。</p>
        <div v-else :class="{ 'form-row': capabilities.commentNotificationsEnabled }">
          <label>昵称<input v-model.trim="commentForm.authorName" required maxlength="60" autocomplete="name" /></label>
          <label v-if="capabilities.commentNotificationsEnabled">邮箱<input v-model.trim="commentForm.email" type="email" maxlength="120" autocomplete="email" /><small>仅用于审核与回复通知，不会公开。</small></label>
        </div>
        <p v-if="!isAuthenticated && !capabilities.commentNotificationsEnabled" class="comment-identity">当前不收集访客邮箱，只需填写昵称即可评论。</p>
        <label>评论内容<textarea v-model.trim="commentForm.content" required maxlength="2000" rows="4"></textarea></label>
        <label v-if="capabilities.commentNotificationsEnabled && (isAuthenticated || commentForm.email)" class="checkbox-line"><input v-model="commentForm.notifyReplies" type="checkbox" /><span>有人回复这条评论时，用邮件通知我</span></label>
        <label class="honeypot-field" aria-hidden="true">网站<input v-model="commentForm.website" tabindex="-1" autocomplete="off" /></label>
        <p v-if="commentError" class="form-error" role="alert">{{ commentError }}</p>
        <p v-if="commentMessage" class="success-message" aria-live="polite">{{ commentMessage }}</p>
        <button type="submit" :disabled="submittingComment">{{ submittingComment ? '提交中...' : '提交评论' }}<Send :size="17" /></button>
      </form>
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
