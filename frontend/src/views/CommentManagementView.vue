<script setup>
import { onMounted, ref, watch } from 'vue'
import { Check, Pin, PinOff, Trash2, X } from 'lucide-vue-next'
import { deleteComment, listAdminComments, reviewComment, setCommentPinned } from '../api/comments'

const comments = ref([])
const loading = ref(true)
const loadError = ref('')
const saving = ref(false)
const error = ref('')
const status = ref('')
const pageMeta = ref(null)
let requestSequence = 0

onMounted(loadComments)

watch(status, () => loadComments(0))

async function loadComments(page = 0) {
  const sequence = ++requestSequence
  loading.value = true
  loadError.value = ''
  try {
    const result = await listAdminComments({ status: status.value, page, size: 20 })
    if (sequence !== requestSequence) return
    comments.value = result.content
    pageMeta.value = result
  } catch (err) {
    if (sequence === requestSequence) loadError.value = err.message
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

async function updateStatus(comment, nextStatus) {
  saving.value = true
  error.value = ''
  try {
    await reviewComment(comment.id, nextStatus)
    await loadComments(pageMeta.value?.page || 0)
  } catch (err) {
    error.value = err.message
  } finally {
    saving.value = false
  }
}

async function removeComment(comment) {
  if (!window.confirm('确定删除这条评论吗？')) {
    return
  }
  saving.value = true
  error.value = ''
  try {
    await deleteComment(comment.id)
    await loadComments(pageMeta.value?.page || 0)
  } catch (err) {
    error.value = err.message
  } finally {
    saving.value = false
  }
}

async function togglePinned(comment) {
  saving.value = true
  error.value = ''
  try {
    await setCommentPinned(comment.id, !comment.pinned)
    await loadComments(pageMeta.value?.page || 0)
  } catch (err) {
    error.value = err.message
  } finally {
    saving.value = false
  }
}

function statusText(value) {
  return {
    PENDING: '待审核',
    APPROVED: '已通过',
    REJECTED: '已拒绝'
  }[value] || value
}

function formatDate(value) {
  return new Date(value).toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit'
  })
}
</script>

<template>
  <section class="admin-page">
    <div class="page-heading compact">
      <p>Comments</p>
      <h1>评论审核</h1>
    </div>

    <p v-if="error" class="form-error global-message" role="alert">{{ error }}</p>

    <section class="admin-toolbar compact-toolbar">
      <select v-model="status" aria-label="按评论状态筛选">
        <option value="">全部状态</option>
        <option value="PENDING">待审核</option>
        <option value="APPROVED">已通过</option>
        <option value="REJECTED">已拒绝</option>
      </select>
    </section>

    <section v-if="loading" class="state">正在加载评论...</section>
    <section v-else-if="loadError" class="state error" role="alert">
      <span>{{ loadError }}</span>
      <button type="button" class="plain-button" @click="loadComments(pageMeta?.page || 0)">重新加载</button>
    </section>

    <section v-else class="admin-panel">
      <div v-if="comments.length === 0" class="empty-state">暂无评论。</div>
      <div v-else class="management-list">
        <article v-for="comment in comments" :key="comment.id" class="management-row comment-row">
          <div class="row-main">
            <strong>{{ comment.authorName }} · {{ statusText(comment.status) }}<span v-if="comment.pinned" class="pinned-label"><Pin :size="12" />已置顶</span></strong>
            <span>《{{ comment.postTitle }}》 · {{ formatDate(comment.createdAt) }} · {{ comment.email || '未留邮箱' }}</span>
            <p>{{ comment.content }}</p>
          </div>
          <button type="button" class="plain-button" :disabled="saving" @click="updateStatus(comment, 'APPROVED')"><Check :size="15" />通过</button>
          <button type="button" class="plain-button" :disabled="saving" @click="updateStatus(comment, 'REJECTED')"><X :size="15" />拒绝</button>
          <button v-if="comment.status === 'APPROVED'" type="button" class="plain-button" :disabled="saving" @click="togglePinned(comment)"><PinOff v-if="comment.pinned" :size="15" /><Pin v-else :size="15" />{{ comment.pinned ? '取消置顶' : '置顶' }}</button>
          <button type="button" class="danger-button" :disabled="saving" @click="removeComment(comment)"><Trash2 :size="15" />删除</button>
        </article>
      </div>
      <nav v-if="pageMeta && pageMeta.totalPages > 1" class="pagination" aria-label="评论管理分页">
        <button type="button" :disabled="pageMeta.first || loading" @click="loadComments(pageMeta.page - 1)">上一页</button>
        <span>第 {{ pageMeta.page + 1 }} / {{ pageMeta.totalPages }} 页 · 共 {{ pageMeta.totalElements }} 条</span>
        <button type="button" :disabled="pageMeta.last || loading" @click="loadComments(pageMeta.page + 1)">下一页</button>
      </nav>
    </section>
  </section>
</template>
