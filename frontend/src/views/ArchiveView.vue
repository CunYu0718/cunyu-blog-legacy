<script setup>
import { computed, ref, watch } from 'vue'
import { ArrowUpRight, FolderOpen, LoaderCircle, Tag, UserRound } from 'lucide-vue-next'
import { useRoute } from 'vue-router'
import { listAuthorPosts, listPosts } from '../api/posts'
import { setPageSeo } from '../utils/seo'

const props = defineProps({ kind: { type: String, required: true } })
const route = useRoute()
const posts = ref([])
const pageMeta = ref(null)
const loading = ref(true)
const loadingMore = ref(false)
const error = ref('')
const loadMoreError = ref('')
let requestSequence = 0

const name = computed(() => String(route.params.name || ''))
const isCategory = computed(() => props.kind === 'category')
const isAuthor = computed(() => props.kind === 'author')
const label = computed(() => isAuthor.value ? '作者' : (isCategory.value ? '分类' : '标签'))
const title = computed(() => `${label.value}：${name.value}`)
const hasMore = computed(() => pageMeta.value && !pageMeta.value.last)

watch([name, () => props.kind], () => loadPosts(), { immediate: true })

async function loadPosts({ append = false } = {}) {
  const sequence = ++requestSequence
  append ? (loadingMore.value = true) : (loading.value = true)
  if (append) {
    loadMoreError.value = ''
  } else {
    error.value = ''
  }
  try {
    const filters = { page: append ? (pageMeta.value?.page ?? -1) + 1 : 0, size: 12 }
    const result = isAuthor.value
      ? await listAuthorPosts(name.value, filters)
      : await listPosts({ ...filters, [isCategory.value ? 'category' : 'tag']: name.value })
    if (sequence !== requestSequence) return
    posts.value = append ? [...posts.value, ...result.content] : result.content
    pageMeta.value = result
    setPageSeo({
      title: title.value,
      description: `浏览村雨计算机学习手记中${label.value}“${name.value}”下的文章。`,
      path: `/${isAuthor.value ? 'authors' : (isCategory.value ? 'categories' : 'tags')}/${encodeURIComponent(name.value)}`,
      noindex: result.totalElements === 0
    })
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

function postPath(post) {
  return `/posts/${encodeURIComponent(post.slug || post.id)}`
}

function formatDate(post) {
  return new Date(post.publishedAt || post.createdAt).toLocaleDateString('zh-CN', {
    year: 'numeric', month: 'long', day: 'numeric'
  })
}
</script>

<template>
  <section class="archive-page">
    <header class="archive-header">
      <span class="archive-icon"><UserRound v-if="isAuthor" :size="24" /><FolderOpen v-else-if="isCategory" :size="24" /><Tag v-else :size="24" /></span>
      <div>
        <p class="eyebrow">Article archive</p>
        <h1>{{ title }}</h1>
        <p>共 {{ pageMeta?.totalElements ?? 0 }} 篇文章</p>
      </div>
    </header>

    <section v-if="loading" class="state" aria-live="polite">正在加载归档...</section>
    <section v-else-if="error" class="state error" role="alert">
      <span>{{ error }}</span>
      <button type="button" class="plain-button" @click="loadPosts()">重新加载</button>
    </section>
    <section v-else-if="posts.length === 0" class="state">这个归档下还没有公开文章。</section>
    <section v-else class="archive-grid">
      <article v-for="post in posts" :key="post.id" class="archive-card">
        <RouterLink :to="postPath(post)" class="archive-card-cover">
          <img v-if="post.coverImageUrl" :src="post.coverImageUrl" :alt="post.title" loading="lazy" decoding="async" />
          <span v-else>{{ post.title.slice(0, 1) }}</span>
        </RouterLink>
        <div>
          <p>{{ post.category || 'Notes' }} · {{ formatDate(post) }}</p>
          <h2><RouterLink :to="postPath(post)">{{ post.title }}</RouterLink></h2>
          <span>{{ post.summary }}</span>
        </div>
        <RouterLink :to="postPath(post)" :aria-label="`阅读《${post.title}》`"><ArrowUpRight :size="19" /></RouterLink>
      </article>
      <button v-if="hasMore" type="button" class="load-more" :disabled="loadingMore" @click="loadPosts({ append: true })">
        <LoaderCircle v-if="loadingMore" :size="17" class="spin" />{{ loadingMore ? '正在加载...' : '加载更多文章' }}
      </button>
      <p v-if="loadMoreError" class="inline-load-error" role="alert">
        {{ loadMoreError }}
        <button type="button" class="text-button" @click="loadPosts({ append: true })">重试</button>
      </p>
    </section>
  </section>
</template>
