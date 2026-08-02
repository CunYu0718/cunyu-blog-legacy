<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ArrowUpRight, Clock3, LoaderCircle, PenLine, Search, X } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { getPostStats, listCategories, listFeaturedPosts, listPosts, listTags } from '../api/posts'
import { getSiteCapabilities } from '../api/site'
import { subscribeToNewsletter } from '../api/subscriptions'
import { canWrite } from '../stores/auth'
import { clearReadingHistory, getReadingHistory } from '../utils/readingHistory'

const route = useRoute()
const router = useRouter()
const posts = ref([])
const featuredPosts = ref([])
const categories = ref([])
const tags = ref([])
const stats = ref({ posts: 0, categories: 0, tags: 0, totalReads: 0 })
const pageMeta = ref(null)
const loading = ref(true)
const loadingMore = ref(false)
const error = ref('')
const loadMoreError = ref('')
const metaError = ref('')
const subscriptionEmail = ref('')
const subscriptionConsent = ref(false)
const subscriptionLoading = ref(false)
const subscriptionMessage = ref('')
const subscriptionError = ref('')
const capabilities = ref({ newsletterEnabled: false })
const readingHistory = ref([])
const query = ref(typeof route.query.q === 'string' ? route.query.q : '')
const activeCategory = ref(typeof route.query.category === 'string' ? route.query.category : '')
const activeTag = ref(typeof route.query.tag === 'string' ? route.query.tag : '')
let searchTimer
let requestSequence = 0
let syncingRoute = false

const latestPost = computed(() => featuredPosts.value[0] || posts.value[0])
const topTags = computed(() => tags.value.slice(0, 12))
const hasMore = computed(() => pageMeta.value && !pageMeta.value.last)
const resultSummary = computed(() => {
  if (loading.value) return '正在更新文章结果'
  const count = pageMeta.value?.totalElements ?? posts.value.length
  const filters = [
    query.value ? `关键词“${query.value}”` : '',
    activeCategory.value ? `分类“${activeCategory.value}”` : '',
    activeTag.value ? `标签“${activeTag.value}”` : ''
  ].filter(Boolean)
  return filters.length ? `${filters.join('、')}，找到 ${count} 篇文章` : `共 ${count} 篇文章`
})

onMounted(async () => {
  readingHistory.value = getReadingHistory()
  await Promise.all([loadPosts(), loadMeta(), loadCapabilities()])
})

watch([query, activeCategory, activeTag], () => {
  if (syncingRoute) return
  window.clearTimeout(searchTimer)
  searchTimer = window.setTimeout(async () => {
    await router.replace({
      query: cleanQuery({ q: query.value, category: activeCategory.value, tag: activeTag.value })
    })
    await loadPosts()
  }, 320)
}, { flush: 'sync' })

watch(
  () => [route.query.q, route.query.category, route.query.tag],
  ([nextQuery, nextCategory, nextTag]) => {
    const values = [nextQuery, nextCategory, nextTag].map((value) => typeof value === 'string' ? value : '')
    if (values[0] === query.value && values[1] === activeCategory.value && values[2] === activeTag.value) return
    syncingRoute = true
    query.value = values[0]
    activeCategory.value = values[1]
    activeTag.value = values[2]
    syncingRoute = false
    loadPosts()
  }
)

onBeforeUnmount(() => window.clearTimeout(searchTimer))

async function loadPosts({ append = false } = {}) {
  const sequence = ++requestSequence
  append ? (loadingMore.value = true) : (loading.value = true)
  if (append) {
    loadMoreError.value = ''
  } else {
    error.value = ''
  }
  try {
    const nextPage = append ? (pageMeta.value?.page ?? -1) + 1 : 0
    const result = await listPosts({
      q: query.value,
      category: activeCategory.value,
      tag: activeTag.value,
      page: nextPage,
      size: 10
    })
    if (sequence !== requestSequence) return
    posts.value = append ? [...posts.value, ...result.content] : result.content
    pageMeta.value = result
  } catch (err) {
    if (sequence === requestSequence) {
      if (append) {
        loadMoreError.value = err.message
      } else {
        error.value = err.message
      }
    }
  } finally {
    if (sequence === requestSequence) {
      loading.value = false
      loadingMore.value = false
    }
  }
}

async function loadMeta() {
  metaError.value = ''
  const results = await Promise.allSettled([
    listFeaturedPosts(), listCategories(), listTags(), getPostStats()
  ])
  if (results[0].status === 'fulfilled') featuredPosts.value = results[0].value
  if (results[1].status === 'fulfilled') categories.value = results[1].value
  if (results[2].status === 'fulfilled') tags.value = results[2].value
  if (results[3].status === 'fulfilled') stats.value = results[3].value
  if (results.some((result) => result.status === 'rejected')) {
    metaError.value = '部分站点信息暂时无法加载，文章阅读不受影响。'
  }
}

async function loadCapabilities() {
  try {
    capabilities.value = await getSiteCapabilities()
  } catch {
    // RSS remains available when the capability endpoint is temporarily unavailable.
  }
}

function resetFilters() {
  query.value = ''
  activeCategory.value = ''
  activeTag.value = ''
}

function postPath(post) {
  return `/posts/${encodeURIComponent(post.slug || post.id)}`
}

function formatDate(post) {
  return new Date(post.publishedAt || post.createdAt).toLocaleDateString('zh-CN', { month: 'long', day: 'numeric' })
}

function splitTags(value) {
  return value ? value.split(/[,，]/).map((tag) => tag.trim()).filter(Boolean) : []
}

function cleanQuery(values) {
  return Object.fromEntries(Object.entries(values).filter(([, value]) => value))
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

function clearHistory() {
  clearReadingHistory()
  readingHistory.value = []
}
</script>

<template>
  <section class="home-hero" aria-labelledby="home-title">
    <img class="hero-background" src="/images/hero-anime-blue.jpg" alt="" aria-hidden="true" fetchpriority="high" decoding="async" />
    <div class="hero-copy">
      <p class="eyebrow">Murasame Blog · 个人知识库</p>
      <h1 id="home-title">村雨博客</h1>
      <p>记录代码、生活与灵感，在雨声里整理每一次思考。</p>
      <div class="hero-actions">
        <a class="hero-primary" href="#latest">浏览文章</a>
        <RouterLink v-if="canWrite" class="hero-secondary" to="/admin/posts/new"><PenLine :size="17" />写文章</RouterLink>
      </div>
    </div>
    <RouterLink v-if="latestPost" class="hero-latest" :to="postPath(latestPost)">
      <span>Latest · {{ latestPost.category || 'Notes' }}</span>
      <strong>{{ latestPost.title }}</strong>
      <ArrowUpRight :size="20" />
    </RouterLink>
  </section>

  <section v-if="featuredPosts.length > 0" class="featured-strip" aria-label="精选文章">
    <article v-for="post in featuredPosts" :key="post.id" class="featured-item">
      <span>{{ post.category || 'Notes' }}</span>
      <RouterLink :to="postPath(post)">{{ post.title }}</RouterLink>
    </article>
  </section>

  <section id="latest" class="content-layout">
    <div class="feed-column">
      <header class="feed-heading">
        <div><p class="eyebrow">Latest writing</p><h2>最近文章</h2></div>
        <span>{{ pageMeta?.totalElements ?? stats.posts }} 篇</span>
      </header>

      <div class="toolbar">
        <label class="search-field"><Search :size="18" /><input v-model.trim="query" type="search" maxlength="120" placeholder="搜索标题、摘要或正文" aria-label="搜索文章" /></label>
        <button v-if="query || activeCategory || activeTag" type="button" class="icon-button" title="清空筛选" aria-label="清空筛选" @click="resetFilters"><X :size="18" /></button>
      </div>
      <p class="results-summary" role="status" aria-live="polite">{{ resultSummary }}</p>

      <section v-if="loading" class="state" aria-live="polite">正在加载文章...</section>
      <section v-else-if="error" class="state error" role="alert">
        <span>{{ error }}</span>
        <button type="button" class="plain-button" @click="loadPosts()">重新加载</button>
      </section>
      <section v-else-if="posts.length === 0" class="state">没有匹配的文章。</section>
      <section v-else class="post-list" :aria-busy="loadingMore">
        <article v-for="post in posts" :key="post.id" class="post-card">
          <RouterLink class="post-card-cover" :to="postPath(post)">
            <img v-if="post.coverImageUrl" :src="post.coverImageUrl" :alt="post.title" loading="lazy" decoding="async" />
            <span v-else>{{ post.title.slice(0, 1) }}</span>
          </RouterLink>
          <div class="post-card-body">
            <div class="post-card-topline"><RouterLink v-if="post.category" :to="{ name: 'category-archive', params: { name: post.category } }">{{ post.category }}</RouterLink><span v-else>Notes</span><span>{{ formatDate(post) }}</span><span>{{ post.readingMinutes || 1 }} 分钟</span></div>
            <h2><RouterLink :to="postPath(post)">{{ post.title }}</RouterLink></h2>
            <p>{{ post.summary }}</p>
            <div class="tag-row">
              <RouterLink v-for="tag in splitTags(post.tags)" :key="tag" :to="{ name: 'tag-archive', params: { name: tag } }">#{{ tag }}</RouterLink>
            </div>
          </div>
          <RouterLink class="read-link" :to="postPath(post)" :aria-label="`阅读《${post.title}》`" title="阅读全文"><ArrowUpRight :size="20" /></RouterLink>
        </article>
        <button v-if="hasMore" type="button" class="load-more" :disabled="loadingMore" @click="loadPosts({ append: true })">
          <LoaderCircle v-if="loadingMore" :size="17" class="spin" />{{ loadingMore ? '正在加载...' : '加载更多文章' }}
        </button>
        <p v-if="loadMoreError" class="inline-load-error" role="alert">
          {{ loadMoreError }}
          <button type="button" class="text-button" @click="loadPosts({ append: true })">重试</button>
        </p>
      </section>
    </div>

    <aside class="sidebar">
      <p v-if="metaError" class="feature-note" role="status">{{ metaError }}</p>
      <section v-if="readingHistory.length" class="sidebar-card reading-history-card">
        <header><h3>继续阅读</h3><button type="button" class="text-button" @click="clearHistory">清除</button></header>
        <RouterLink v-for="item in readingHistory.slice(0, 3)" :key="item.path" :to="{ path: item.path, query: { resume: '1' } }">
          <span><Clock3 :size="14" />{{ item.progress >= 95 ? '已读完' : `已读 ${item.progress}%` }}</span>
          <strong>{{ item.title }}</strong>
        </RouterLink>
        <small>阅读记录只保存在当前设备。</small>
      </section>
      <section class="sidebar-card stats-card">
        <div><strong>{{ stats.posts }}</strong><span>文章</span></div>
        <div><strong>{{ stats.categories }}</strong><span>分类</span></div>
        <div><strong>{{ stats.totalReads }}</strong><span>阅读</span></div>
      </section>
      <section class="sidebar-card"><h3>分类</h3><div class="filter-list"><RouterLink v-for="category in categories" :key="category" :to="{ name: 'category-archive', params: { name: category } }">{{ category }}</RouterLink></div></section>
      <section class="sidebar-card"><h3>标签</h3><div class="tag-cloud"><RouterLink v-for="tag in topTags" :key="tag" :to="{ name: 'tag-archive', params: { name: tag } }">#{{ tag }}</RouterLink></div></section>
      <section class="sidebar-card feed-card">
        <h3>订阅更新</h3>
        <form v-if="capabilities.newsletterEnabled" class="subscription-form" @submit.prevent="subscribe">
          <label>邮箱<input v-model.trim="subscriptionEmail" type="email" required maxlength="120" autocomplete="email" placeholder="you@example.com" /></label>
          <label class="checkbox-line"><input v-model="subscriptionConsent" type="checkbox" required /><span>同意按<RouterLink to="/privacy">隐私说明</RouterLink>接收新文章通知</span></label>
          <p v-if="subscriptionError" class="form-error" role="alert">{{ subscriptionError }}</p>
          <p v-if="subscriptionMessage" class="success-message" aria-live="polite">{{ subscriptionMessage }}</p>
          <button type="submit" :disabled="subscriptionLoading">{{ subscriptionLoading ? '提交中...' : '邮件订阅' }}</button>
        </form>
        <p v-else class="feature-note">邮件订阅暂未开放，RSS 仍会同步全部新文章。</p>
        <a href="/rss.xml" target="_blank" rel="alternate noopener noreferrer">使用 RSS Feed</a>
      </section>
    </aside>
  </section>
</template>
