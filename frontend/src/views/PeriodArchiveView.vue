<script setup>
import { computed, ref, watch } from 'vue'
import { ArrowLeft, ArrowUpRight, LoaderCircle } from 'lucide-vue-next'
import { listArchivePosts } from '../api/posts'
import { setPageSeo } from '../utils/seo'

const props = defineProps({
  year: { type: String, required: true },
  month: { type: String, required: true }
})

const posts = ref([])
const pageMeta = ref(null)
const loading = ref(true)
const loadingMore = ref(false)
const error = ref('')
const loadMoreError = ref('')
let requestSequence = 0

const numericYear = computed(() => Number(props.year))
const numericMonth = computed(() => Number(props.month))
const title = computed(() => `${numericYear.value} 年 ${numericMonth.value} 月`)
const validPeriod = computed(() => Number.isInteger(numericYear.value) && numericYear.value >= 2000 && numericYear.value <= 9999 && Number.isInteger(numericMonth.value) && numericMonth.value >= 1 && numericMonth.value <= 12)
const hasMore = computed(() => pageMeta.value && !pageMeta.value.last)

watch(() => [props.year, props.month], () => loadPosts(), { immediate: true })

async function loadPosts({ append = false } = {}) {
  const sequence = ++requestSequence
  if (!validPeriod.value) {
    error.value = '归档年月无效。'
    loading.value = false
    setPageSeo({ title: '归档不存在', path: window.location.pathname, noindex: true })
    return
  }
  append ? (loadingMore.value = true) : (loading.value = true)
  append ? (loadMoreError.value = '') : (error.value = '')
  try {
    const page = append ? (pageMeta.value?.page ?? -1) + 1 : 0
    const result = await listArchivePosts(numericYear.value, numericMonth.value, { page, size: 10 })
    if (sequence !== requestSequence) return
    posts.value = append ? [...posts.value, ...result.content] : result.content
    pageMeta.value = result
    setPageSeo({
      title: `${title.value}文章归档`,
      description: `浏览村雨计算机学习手记在${title.value}发布的实践记录。`,
      path: `/archives/${numericYear.value}/${numericMonth.value}`,
      noindex: result.totalElements === 0
    })
  } catch (err) {
    if (sequence === requestSequence) append ? (loadMoreError.value = err.message) : (error.value = err.message)
  } finally {
    if (sequence === requestSequence) {
      loading.value = false
      loadingMore.value = false
    }
  }
}

function postPath(post) {
  return `/posts/${encodeURIComponent(post.slug || post.id)}`
}

function formatDate(post) {
  return new Date(post.publishedAt || post.createdAt).toLocaleDateString('zh-CN', { month: 'long', day: 'numeric' })
}
</script>

<template>
  <section class="period-archive page-surface">
    <RouterLink class="back-link" to="/archives"><ArrowLeft :size="17" />返回全部归档</RouterLink>
    <header class="page-heading compact">
      <p>Monthly Archive</p>
      <h1>{{ title }}</h1>
      <span>{{ pageMeta?.totalElements ?? 0 }} 篇文章</span>
    </header>

    <section v-if="loading" class="state" aria-live="polite">正在加载这个月的文章...</section>
    <section v-else-if="error" class="state error" role="alert">
      <span>{{ error }}</span>
      <button type="button" class="plain-button" @click="loadPosts()">重新加载</button>
    </section>
    <section v-else-if="posts.length === 0" class="state">这个月没有公开文章。</section>
    <section v-else class="post-list archive-post-list">
      <article v-for="post in posts" :key="post.id" class="post-card compact-post-card">
        <div class="post-card-body">
          <div class="post-card-topline"><span>{{ formatDate(post) }}</span><span>{{ post.category || 'Notes' }}</span><span>{{ post.readingMinutes || 1 }} 分钟</span></div>
          <h2><RouterLink :to="postPath(post)">{{ post.title }}</RouterLink></h2>
          <p>{{ post.summary }}</p>
        </div>
        <RouterLink class="read-link" :to="postPath(post)" :aria-label="`阅读《${post.title}》`"><ArrowUpRight :size="20" /></RouterLink>
      </article>
      <button v-if="hasMore" type="button" class="load-more" :disabled="loadingMore" @click="loadPosts({ append: true })">
        <LoaderCircle v-if="loadingMore" :size="17" class="spin" />{{ loadingMore ? '正在加载...' : '加载更多文章' }}
      </button>
      <p v-if="loadMoreError" class="inline-load-error" role="alert">{{ loadMoreError }} <button type="button" class="text-button" @click="loadPosts({ append: true })">重试</button></p>
    </section>
  </section>
</template>
