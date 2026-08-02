<script setup>
import { computed, onMounted, ref } from 'vue'
import { Download, Eye, FilePlus2, FileText, List, MessageSquare, Tags, TrendingUp, Users } from 'lucide-vue-next'
import { getAdminAnalytics, getAdminStats } from '../api/admin'
import { listAdminComments } from '../api/comments'
import { listAdminPosts, listCategories, listPosts, listTags } from '../api/posts'
import { authState, canWrite, isAdmin } from '../stores/auth'

const posts = ref([])
const comments = ref([])
const stats = ref(null)
const categories = ref([])
const tags = ref([])
const loading = ref(true)
const error = ref('')
const warning = ref('')
const analytics = ref({ last7Days: 0, last30Days: 0, trend: [], topPosts: [] })
const showAnalyticsTable = ref(false)

const activePosts = computed(() => posts.value.filter((post) => post.status !== 'TRASHED'))
const totalReads = computed(() => activePosts.value.reduce((sum, post) => sum + (post.viewCount || 0), 0))
const analyticsMax = computed(() => Math.max(1, ...analytics.value.trend.map((item) => item.views)))

function statusText(value) {
  return {
    PUBLISHED: '已发布',
    DRAFT: '草稿',
    SCHEDULED: '定时发布'
  }[value] || '已发布'
}

onMounted(loadDashboard)

function exportAnalytics() {
  const rows = [
    ['日期', '阅读量'],
    ...analytics.value.trend.map((point) => [point.date, point.views]),
    [],
    ['热门文章', '近 30 天阅读量'],
    ...analytics.value.topPosts.map((post) => [post.title, post.views])
  ]
  const csv = `\uFEFF${rows.map((row) => row.map(csvCell).join(',')).join('\n')}`
  const url = URL.createObjectURL(new Blob([csv], { type: 'text/csv;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = `cunyu-analytics-${new Date().toISOString().slice(0, 10)}.csv`
  link.click()
  URL.revokeObjectURL(url)
}

function csvCell(value = '') {
  return `"${String(value).replaceAll('"', '""')}"`
}

async function loadDashboard() {
  loading.value = true
  error.value = ''
  warning.value = ''
  const results = await Promise.allSettled([
    canWrite.value ? listAdminPosts({ size: 6 }).then((result) => result.content) : listPosts({ size: 6 }).then((result) => result.content),
    listCategories(),
    listTags(),
    getAdminStats(),
    getAdminAnalytics(),
    canWrite.value ? listAdminComments({ status: 'PENDING', size: 5 }).then((result) => result.content) : Promise.resolve([])
  ])
  const targets = [posts, categories, tags, stats, analytics, comments]
  results.forEach((result, index) => {
    if (result.status === 'fulfilled') targets[index].value = result.value
  })
  const failures = results.filter((result) => result.status === 'rejected')
  if (failures.length === results.length) {
    error.value = failures[0].reason?.message || '后台数据暂时无法加载'
  } else if (failures.length > 0) {
    warning.value = '部分后台数据暂时无法加载，已显示其余可用信息。'
  }
  loading.value = false
}
</script>

<template>
  <section class="admin-page">
    <section class="admin-welcome">
      <div class="page-heading compact">
        <p>Dashboard</p>
        <h1>你好，{{ authState.user.displayName }}</h1>
        <span>这里是今天的内容概览。</span>
      </div>
      <div class="admin-actions">
        <RouterLink v-if="canWrite" class="primary-link" to="/admin/posts/new"><FilePlus2 :size="18" />写文章</RouterLink>
        <RouterLink v-if="canWrite" class="ghost-link" to="/admin/posts"><FileText :size="18" />文章</RouterLink>
        <RouterLink v-if="canWrite" class="ghost-link" to="/admin/comments"><MessageSquare :size="18" />评论</RouterLink>
        <RouterLink v-if="isAdmin" class="ghost-link" to="/admin/users"><Users :size="18" />用户</RouterLink>
      </div>
    </section>

    <p v-if="warning" class="feature-note global-message" role="status">{{ warning }}</p>

    <section v-if="loading" class="state">正在加载后台数据...</section>
    <section v-else-if="error" class="state error" role="alert">
      <span>{{ error }}</span>
      <button type="button" class="plain-button" @click="loadDashboard">重新加载</button>
    </section>

    <section v-else class="admin-grid">
      <article class="metric-card">
        <span><FileText :size="17" />文章</span>
        <strong>{{ stats?.posts ?? activePosts.length }}</strong>
      </article>
      <article class="metric-card">
        <span>已发布</span>
        <strong>{{ stats?.publishedPosts ?? activePosts.filter((post) => post.status === 'PUBLISHED').length }}</strong>
      </article>
      <article class="metric-card">
        <span>草稿</span>
        <strong>{{ stats?.draftPosts ?? activePosts.filter((post) => post.status === 'DRAFT').length }}</strong>
      </article>
      <article class="metric-card">
        <span>定时</span>
        <strong>{{ stats?.scheduledPosts ?? activePosts.filter((post) => post.status === 'SCHEDULED').length }}</strong>
      </article>
      <article class="metric-card">
        <span><Tags :size="17" />分类</span>
        <strong>{{ stats?.categories ?? categories.length }}</strong>
      </article>
      <article class="metric-card">
        <span>标签</span>
        <strong>{{ stats?.tags ?? tags.length }}</strong>
      </article>
      <article class="metric-card">
        <span>阅读</span>
        <strong>{{ stats?.totalReads ?? totalReads }}</strong>
      </article>
      <article class="metric-card">
        <span>待审评论</span>
        <strong>{{ stats?.pendingComments ?? comments.length }}</strong>
      </article>
    </section>

    <template v-if="!loading && !error">
    <section class="admin-panel">
      <h2>最近文章</h2>
      <div class="admin-list">
        <article v-for="post in activePosts.slice(0, 6)" :key="post.id">
          <div>
            <strong>{{ post.title }}</strong>
            <span>{{ post.category || 'Notes' }} · {{ statusText(post.status) }} · {{ post.viewCount || 0 }} 阅读</span>
          </div>
          <RouterLink v-if="canWrite" :to="`/admin/posts/${post.id}/edit`">编辑</RouterLink>
          <RouterLink v-else :to="`/posts/${encodeURIComponent(post.slug || post.id)}`">查看</RouterLink>
        </article>
      </div>
    </section>

    <section class="admin-panel analytics-panel">
      <header class="panel-heading-row">
        <div><h2>阅读趋势</h2><p>统计从本次升级后开始累计，不采集访客身份。</p></div>
        <div class="analytics-heading-actions">
          <div class="analytics-totals"><span><Eye :size="15" />7 天 <strong>{{ analytics.last7Days }}</strong></span><span><TrendingUp :size="15" />30 天 <strong>{{ analytics.last30Days }}</strong></span></div>
          <button type="button" class="plain-button" :aria-expanded="showAnalyticsTable" aria-controls="analytics-data-table" @click="showAnalyticsTable = !showAnalyticsTable"><List :size="15" />{{ showAnalyticsTable ? '隐藏数据' : '查看数据' }}</button>
          <button type="button" class="plain-button" @click="exportAnalytics"><Download :size="15" />导出 CSV</button>
        </div>
      </header>
      <div class="analytics-layout">
        <div class="analytics-chart" aria-label="最近 30 天阅读趋势">
          <div v-for="(point, index) in analytics.trend" :key="point.date" class="analytics-bar-column" :title="`${point.date}：${point.views} 次阅读`">
            <span class="analytics-bar" :style="{ height: `${Math.max(3, point.views / analyticsMax * 100)}%` }"></span>
            <small v-if="point.date.endsWith('-01') || index === analytics.trend.length - 1">{{ point.date.slice(5) }}</small>
          </div>
        </div>
        <div class="top-posts">
          <h3>近 30 天热门文章</h3>
          <p v-if="analytics.topPosts.length === 0" class="empty-state">暂无新的阅读数据。</p>
          <ol v-else>
            <li v-for="item in analytics.topPosts" :key="item.postId"><RouterLink :to="`/posts/${item.postId}`">{{ item.title }}</RouterLink><strong>{{ item.views }}</strong></li>
          </ol>
        </div>
      </div>
      <div v-if="showAnalyticsTable" id="analytics-data-table" class="analytics-table-wrap">
        <table>
          <caption>最近 30 天每日阅读量</caption>
          <thead><tr><th scope="col">日期</th><th scope="col">阅读量</th></tr></thead>
          <tbody><tr v-for="point in analytics.trend" :key="point.date"><th scope="row">{{ point.date }}</th><td>{{ point.views }}</td></tr></tbody>
        </table>
      </div>
    </section>

    <section v-if="canWrite" class="admin-panel">
      <h2>待审核评论</h2>
      <div v-if="comments.length === 0" class="empty-state">暂无待审核评论。</div>
      <div v-else class="admin-list">
        <article v-for="comment in comments.slice(0, 5)" :key="comment.id">
          <div>
            <strong>{{ comment.authorName }} 评论了《{{ comment.postTitle }}》</strong>
            <span>{{ comment.content }}</span>
          </div>
          <RouterLink to="/admin/comments">审核</RouterLink>
        </article>
      </div>
    </section>
    </template>
  </section>
</template>
