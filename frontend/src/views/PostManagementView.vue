<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Archive, Edit3, Plus, RotateCcw, Search, Star, StarOff, Trash2 } from 'lucide-vue-next'
import { deletePost, listAdminPosts, purgePost, restorePost, updatePost } from '../api/posts'
import { getAdminStats, getTaxonomy } from '../api/admin'

const posts = ref([])
const loading = ref(true)
const loadError = ref('')
const error = ref('')
const lookupWarning = ref('')
const query = ref('')
const category = ref('')
const status = ref('')
const busyId = ref(null)
const pageMeta = ref(null)
const categories = ref([])
const stats = ref(null)
let searchTimer
let requestSequence = 0

const statusOptions = [
  { value: '', label: '全部' },
  { value: 'PUBLISHED', label: '已发布' },
  { value: 'DRAFT', label: '草稿' },
  { value: 'SCHEDULED', label: '定时' },
  { value: 'TRASHED', label: '回收站' }
]

const statusCounts = computed(() => Object.fromEntries(statusOptions.map((item) => [
  item.value,
  {
    '': stats.value?.posts,
    PUBLISHED: stats.value?.publishedPosts,
    DRAFT: stats.value?.draftPosts,
    SCHEDULED: stats.value?.scheduledPosts,
    TRASHED: stats.value?.trashedPosts
  }[item.value] ?? 0
])))

onMounted(async () => {
  await Promise.all([loadPosts(), loadLookups()])
})

watch([query, category, status], () => {
  window.clearTimeout(searchTimer)
  searchTimer = window.setTimeout(() => loadPosts(0), 280)
})

onBeforeUnmount(() => window.clearTimeout(searchTimer))

async function loadPosts(page = 0) {
  const sequence = ++requestSequence
  loading.value = true
  loadError.value = ''
  try {
    const result = await listAdminPosts({ q: query.value, category: category.value, status: status.value, page, size: 12 })
    if (sequence !== requestSequence) return
    posts.value = result.content
    pageMeta.value = result
  } catch (err) {
    if (sequence === requestSequence) loadError.value = err.message
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

async function loadLookups() {
  lookupWarning.value = ''
  const [taxonomyResult, statsResult] = await Promise.allSettled([getTaxonomy(), getAdminStats()])
  if (taxonomyResult.status === 'fulfilled') {
    categories.value = taxonomyResult.value.categories.map((item) => item.name)
  }
  if (statsResult.status === 'fulfilled') stats.value = statsResult.value
  if (taxonomyResult.status === 'rejected' || statsResult.status === 'rejected') {
    lookupWarning.value = '部分统计或筛选信息暂时无法加载。'
  }
}

function toPayload(post, overrides = {}) {
  return {
    slug: post.slug,
    title: post.title,
    summary: post.summary,
    content: post.content,
    author: post.author,
    category: post.category,
    tags: post.tags,
    coverImageUrl: post.coverImageUrl,
    featured: post.featured,
    status: post.status,
    scheduledAt: post.scheduledAt,
    ...overrides
  }
}

async function runFor(post, action) {
  busyId.value = post.id
  error.value = ''
  try {
    await action()
    await Promise.all([loadPosts(pageMeta.value?.page || 0), loadLookups()])
  } catch (err) {
    error.value = err.message
  } finally {
    busyId.value = null
  }
}

function toggleFeatured(post) {
  runFor(post, () => updatePost(post.id, toPayload(post, { featured: !post.featured })))
}

function moveToTrash(post) {
  if (!window.confirm(`确定将《${post.title}》移入回收站吗？`)) {
    return
  }
  runFor(post, () => deletePost(post.id))
}

function restore(post) {
  runFor(post, () => restorePost(post.id))
}

function purge(post) {
  if (!window.confirm(`永久删除《${post.title}》及其旧版本历史评论数据？此操作无法撤销。`)) {
    return
  }
  runFor(post, () => purgePost(post.id))
}

function statusText(value) {
  return {
    PUBLISHED: '已发布',
    DRAFT: '草稿',
    SCHEDULED: '定时发布',
    TRASHED: '回收站'
  }[value] || value
}

function formatDate(value) {
  if (!value) {
    return ''
  }
  return new Date(value).toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}
</script>

<template>
  <section class="admin-page">
    <div class="admin-title-row">
      <div class="page-heading compact">
        <p>Posts</p>
        <h1>文章管理</h1>
      </div>
      <RouterLink class="primary-link" to="/admin/posts/new"><Plus :size="18" />新建文章</RouterLink>
    </div>

    <p v-if="error" class="form-error global-message" role="alert">{{ error }}</p>
    <p v-if="lookupWarning" class="feature-note global-message" role="status">{{ lookupWarning }}</p>

    <div class="status-tabs" role="group" aria-label="文章状态筛选">
      <button
        v-for="item in statusOptions"
        :key="item.value"
        type="button"
        :class="{ active: status === item.value }"
        @click="status = item.value"
      >
        {{ item.label }} <span>{{ statusCounts[item.value] }}</span>
      </button>
    </div>

    <section class="admin-toolbar posts-toolbar">
      <label class="search-field">
        <Search :size="18" />
        <input v-model.trim="query" type="search" maxlength="120" placeholder="搜索标题、摘要或作者" aria-label="搜索文章" />
      </label>
      <select v-model="category" aria-label="按分类筛选">
        <option value="">全部分类</option>
        <option v-for="item in categories" :key="item" :value="item">{{ item }}</option>
      </select>
    </section>

    <section v-if="loading" class="state">正在加载文章...</section>
    <section v-else-if="loadError" class="state error" role="alert">
      <span>{{ loadError }}</span>
      <button type="button" class="plain-button" @click="loadPosts(pageMeta?.page || 0)">重新加载</button>
    </section>

    <section v-else class="admin-panel">
      <div v-if="posts.length === 0" class="empty-state">当前筛选下没有文章。</div>
      <div v-else class="management-list">
        <article v-for="post in posts" :key="post.id" class="management-row post-management-row">
          <div class="row-cover">
            <img v-if="post.coverImageUrl" :src="post.coverImageUrl" :alt="post.title" />
            <span v-else>{{ post.title.slice(0, 1) }}</span>
          </div>
          <div class="row-main">
            <div class="row-title-line">
              <strong>{{ post.title }}</strong>
              <span class="status-badge" :class="`status-${post.status?.toLowerCase()}`">{{ statusText(post.status) }}</span>
              <span v-if="post.featured" class="featured-badge">精选</span>
            </div>
            <span>
              {{ post.category || '未分类' }} ·
              {{ post.status === 'SCHEDULED' ? formatDate(post.scheduledAt) : formatDate(post.updatedAt) }} ·
              {{ post.viewCount || 0 }} 阅读
            </span>
            <p>{{ post.summary }}</p>
          </div>
          <div class="row-actions">
            <template v-if="post.status !== 'TRASHED'">
              <button
                type="button"
                class="plain-button"
                :disabled="busyId === post.id"
                @click="toggleFeatured(post)"
              >
                <StarOff v-if="post.featured" :size="16" />
                <Star v-else :size="16" />
                {{ post.featured ? '取消精选' : '设为精选' }}
              </button>
              <RouterLink class="ghost-link" :to="`/admin/posts/${post.id}/edit`"><Edit3 :size="16" />编辑</RouterLink>
              <button type="button" class="danger-button" :disabled="busyId === post.id" @click="moveToTrash(post)"><Archive :size="16" />移入回收站</button>
            </template>
            <template v-else>
              <button type="button" class="plain-button" :disabled="busyId === post.id" @click="restore(post)"><RotateCcw :size="16" />恢复为草稿</button>
              <button type="button" class="danger-button" :disabled="busyId === post.id" @click="purge(post)"><Trash2 :size="16" />永久删除</button>
            </template>
          </div>
        </article>
      </div>
      <nav v-if="pageMeta && pageMeta.totalPages > 1" class="pagination" aria-label="文章管理分页">
        <button type="button" :disabled="pageMeta.first || loading" @click="loadPosts(pageMeta.page - 1)">上一页</button>
        <span>第 {{ pageMeta.page + 1 }} / {{ pageMeta.totalPages }} 页 · 共 {{ pageMeta.totalElements }} 篇</span>
        <button type="button" :disabled="pageMeta.last || loading" @click="loadPosts(pageMeta.page + 1)">下一页</button>
      </nav>
    </section>
  </section>
</template>
