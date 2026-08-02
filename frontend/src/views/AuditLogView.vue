<script setup>
import { onMounted, ref } from 'vue'
import { ChevronLeft, ChevronRight } from 'lucide-vue-next'
import { listAuditLogs } from '../api/admin'

const logs = ref([])
const meta = ref(null)
const page = ref(0)
const loading = ref(true)
const error = ref('')

onMounted(load)

async function load(nextPage = page.value) {
  loading.value = true
  error.value = ''
  try {
    const result = await listAuditLogs(nextPage)
    logs.value = result.content
    meta.value = result
    page.value = result.page
  } catch (err) {
    error.value = err.message
  } finally {
    loading.value = false
  }
}

function formatDate(value) {
  return new Date(value).toLocaleString('zh-CN')
}
</script>

<template>
  <section class="admin-page">
    <div class="page-heading compact">
      <p>Audit</p>
      <h1>操作审计</h1>
    </div>
    <section v-if="loading" class="state">正在加载操作记录...</section>
    <section v-else-if="error" class="state error" role="alert">
      <span>{{ error }}</span>
      <button type="button" class="plain-button" @click="load()">重新加载</button>
    </section>
    <section v-else class="admin-panel">
      <div v-if="logs.length === 0" class="empty-state">暂无操作记录。</div>
      <div v-else class="audit-list">
        <article v-for="log in logs" :key="log.id">
          <div><strong>{{ log.actorName }}</strong><span>{{ log.action }} · {{ log.entityType }} {{ log.entityId || '' }}</span></div>
          <p>{{ log.details || '—' }}</p>
          <span>{{ log.ipAddress || '未知地址' }} · {{ formatDate(log.createdAt) }}</span>
        </article>
      </div>
      <nav v-if="meta && meta.totalPages > 1" class="pagination" aria-label="审计记录分页">
        <button type="button" :disabled="meta.first" @click="load(page - 1)"><ChevronLeft :size="16" />上一页</button>
        <span>第 {{ page + 1 }} / {{ meta.totalPages }} 页</span>
        <button type="button" :disabled="meta.last" @click="load(page + 1)">下一页<ChevronRight :size="16" /></button>
      </nav>
    </section>
  </section>
</template>
