<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { AlertCircle, ArrowLeft, CheckCircle2, History, ImagePlus, RotateCcw, Save, Upload } from 'lucide-vue-next'
import { onBeforeRouteLeave, useRouter } from 'vue-router'
import {
  createPost, deleteEditorDraft, getAdminPost, getEditorDraft, listPostRevisions,
  restorePostRevision, saveEditorDraft, updatePost, uploadContentImage, uploadCover
} from '../api/posts'
import { renderMarkdown } from '../utils/markdown'

const props = defineProps({
  id: {
    type: String,
    default: ''
  }
})

const router = useRouter()
const saving = ref(false)
const uploadingCover = ref(false)
const uploadingImage = ref(false)
const loading = ref(Boolean(props.id))
const loadError = ref('')
const error = ref('')
const message = ref('')
const dirty = ref(false)
const hydrated = ref(false)
const localSavedAt = ref('')
const serverSavedAt = ref('')
const pendingDraft = ref(null)
const revisions = ref([])
const revisionMeta = ref(null)
const revisionsLoading = ref(false)
const revisionsLoadingMore = ref(false)
const revisionLoadError = ref('')
const failedRevisionPage = ref(0)
const restoringRevision = ref(null)
const contentInput = ref(null)
let saveTimer
let draftSavePromise = Promise.resolve()
let revisionRequestSequence = 0

const form = reactive({
  slug: '',
  title: '',
  summary: '',
  content: '',
  author: 'Admin',
  category: '技术',
  tags: '',
  coverImageUrl: '',
  featured: false,
  status: 'DRAFT',
  scheduledAt: ''
})

const preview = computed(() => renderMarkdown(form.content))
const storageKey = computed(() => `blog-editor-draft-${props.id || 'new'}`)
const draftKey = computed(() => props.id ? `post-${props.id}` : 'new')
const submitLabel = computed(() => ({
  DRAFT: '保存草稿',
  PUBLISHED: '发布文章',
  SCHEDULED: '安排发布'
}[form.status] || '保存文章'))
const estimatedReadingMinutes = computed(() => Math.max(1, Math.ceil(form.content.trim().length / 500)))
const previewSlug = computed(() => form.slug.trim() || '根据标题自动生成')
const publishChecks = computed(() => [
  { label: '标题完整', detail: `${form.title.length}/120`, ready: form.title.trim().length >= 4, blocking: true },
  { label: '摘要适合搜索与分享', detail: `${form.summary.length}/240，建议 60–160`, ready: form.summary.trim().length >= 60 && form.summary.length <= 160, blocking: false },
  { label: '正文具有可读内容', detail: `${form.content.trim().length} 字符 · 约 ${estimatedReadingMinutes.value} 分钟`, ready: form.content.trim().length >= 300, blocking: true },
  { label: '封面可用于文章卡片', detail: form.coverImageUrl ? '已设置' : '尚未设置', ready: Boolean(form.coverImageUrl.trim()), blocking: true },
  { label: '作者、分类与标签', detail: form.tags.trim() ? '已补齐' : '建议至少添加一个标签', ready: Boolean(form.author.trim() && form.category.trim() && form.tags.trim()), blocking: false },
  { label: '固定链接清晰', detail: previewSlug.value, ready: !form.slug || /^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(form.slug), blocking: false }
])
const blockingChecksReady = computed(() => publishChecks.value.filter((item) => item.blocking).every((item) => item.ready))

onMounted(loadEditor)

watch(form, () => {
  if (!hydrated.value) {
    return
  }
  dirty.value = true
  window.clearTimeout(saveTimer)
  saveTimer = window.setTimeout(() => {
    draftSavePromise = saveDrafts()
  }, 900)
}, { deep: true })

onBeforeUnmount(() => {
  window.clearTimeout(saveTimer)
  window.removeEventListener('beforeunload', handleBeforeUnload)
})

onBeforeRouteLeave(() => {
  if (!dirty.value || saving.value) {
    return true
  }
  return window.confirm('文章还有未提交的修改，确定离开吗？')
})

async function loadEditor() {
  loading.value = Boolean(props.id)
  loadError.value = ''
  error.value = ''
  let serverUpdatedAt = null
  try {
    if (props.id) {
      const post = await getAdminPost(props.id)
      assignForm(post)
      serverUpdatedAt = post.updatedAt
    }
  } catch (err) {
    loadError.value = err.message
    loading.value = false
    return
  }

  if (props.id) {
    await loadRevisions()
  }

  try {
    const remoteDraft = await getEditorDraft(draftKey.value)
    if (remoteDraft?.payload && (!serverUpdatedAt || new Date(remoteDraft.updatedAt) > new Date(serverUpdatedAt))) {
      pendingDraft.value = { form: remoteDraft.payload, savedAt: remoteDraft.updatedAt, source: 'server' }
    }
  } catch {
    // Local draft recovery remains available when cloud drafts cannot be loaded.
  } finally {
    findLocalDraft(serverUpdatedAt)
    loading.value = false
    hydrated.value = true
    window.addEventListener('beforeunload', handleBeforeUnload)
  }
}

async function loadRevisions(page = 0, append = false) {
  const sequence = ++revisionRequestSequence
  failedRevisionPage.value = page
  revisionLoadError.value = ''
  if (append) {
    revisionsLoadingMore.value = true
  } else {
    revisionsLoading.value = true
  }
  try {
    const result = await listPostRevisions(props.id, { page, size: 10 })
    if (sequence !== revisionRequestSequence) return false
    revisions.value = append ? [...revisions.value, ...result.content] : result.content
    revisionMeta.value = result
    return true
  } catch (err) {
    if (sequence === revisionRequestSequence) revisionLoadError.value = err.message
    return false
  } finally {
    if (sequence === revisionRequestSequence) {
      revisionsLoading.value = false
      revisionsLoadingMore.value = false
    }
  }
}

function assignForm(post) {
  form.slug = post.slug || ''
  form.title = post.title || ''
  form.summary = post.summary || ''
  form.content = post.content || ''
  form.author = post.author || 'Admin'
  form.category = post.category || '技术'
  form.tags = post.tags || ''
  form.coverImageUrl = post.coverImageUrl || ''
  form.featured = Boolean(post.featured)
  form.status = post.status === 'TRASHED' ? 'DRAFT' : (post.status || 'DRAFT')
  form.scheduledAt = toDateTimeLocal(post.scheduledAt)
}

function findLocalDraft(serverUpdatedAt) {
  try {
    const saved = JSON.parse(localStorage.getItem(storageKey.value))
    if (!saved?.form) {
      return
    }
    const latestKnown = Math.max(
      serverUpdatedAt ? new Date(serverUpdatedAt).getTime() : 0,
      pendingDraft.value ? new Date(pendingDraft.value.savedAt).getTime() : 0
    )
    if (new Date(saved.savedAt).getTime() > latestKnown) {
      saved.source = 'local'
      pendingDraft.value = saved
    }
  } catch {
    try {
      localStorage.removeItem(storageKey.value)
    } catch {
      // Browser storage may be unavailable rather than merely malformed.
    }
  }
}

function restoreLocalDraft() {
  if (!pendingDraft.value) {
    return
  }
  const source = pendingDraft.value.source
  Object.assign(form, pendingDraft.value.form)
  localSavedAt.value = pendingDraft.value.savedAt
  pendingDraft.value = null
  dirty.value = true
  message.value = `已恢复${source === 'server' ? '云端' : '本地'}草稿`
}

async function discardLocalDraft() {
  try {
    localStorage.removeItem(storageKey.value)
  } catch {
    // The current editor can still ignore an unavailable local draft store.
  }
  if (pendingDraft.value?.source === 'server') {
    try {
      await deleteEditorDraft(draftKey.value)
    } catch {
      message.value = '已在本次编辑中忽略草稿；云端草稿暂时无法清理。'
    }
  }
  pendingDraft.value = null
}

function saveLocalDraft() {
  try {
    const savedAt = new Date().toISOString()
    localStorage.setItem(storageKey.value, JSON.stringify({
      savedAt,
      form: { ...form }
    }))
    localSavedAt.value = savedAt
  } catch {
    // Cloud autosave remains available when browser storage is full or disabled.
  }
}

async function saveDrafts() {
  saveLocalDraft()
  try {
    const saved = await saveEditorDraft(draftKey.value, { ...form })
    serverSavedAt.value = saved.updatedAt
  } catch {
    // Local autosave remains available while the server is temporarily unreachable.
  }
}

function handleBeforeUnload(event) {
  if (!dirty.value) {
    return
  }
  event.preventDefault()
  event.returnValue = ''
}

function selectStatus(nextStatus) {
  form.status = nextStatus
  if (nextStatus === 'SCHEDULED' && !form.scheduledAt) {
    const nextHour = new Date(Date.now() + 60 * 60 * 1000)
    nextHour.setMinutes(0, 0, 0)
    form.scheduledAt = toDateTimeLocal(nextHour.toISOString())
  }
}

async function handleCoverChange(event) {
  const file = event.target.files?.[0]
  if (!file) {
    return
  }
  uploadingCover.value = true
  error.value = ''
  try {
    const uploaded = await uploadCover(file)
    form.coverImageUrl = uploaded.url
  } catch (err) {
    error.value = err.message
  } finally {
    uploadingCover.value = false
    event.target.value = ''
  }
}

async function handleContentImage(event) {
  const file = event.target.files?.[0]
  if (!file) {
    return
  }
  uploadingImage.value = true
  error.value = ''
  try {
    const uploaded = await uploadContentImage(file)
    const textarea = contentInput.value
    const start = textarea?.selectionStart ?? form.content.length
    const end = textarea?.selectionEnd ?? start
    const markdown = `\n![图片](${uploaded.url})\n`
    form.content = `${form.content.slice(0, start)}${markdown}${form.content.slice(end)}`
    await nextTick()
    const cursor = start + markdown.length
    textarea?.focus()
    textarea?.setSelectionRange(cursor, cursor)
  } catch (err) {
    error.value = err.message
  } finally {
    uploadingImage.value = false
    event.target.value = ''
  }
}

async function submit(nextStatus = form.status) {
  if (!form.coverImageUrl.trim()) {
    error.value = '请上传或填写文章封面'
    return
  }
  if (nextStatus === 'SCHEDULED' && !form.scheduledAt) {
    error.value = '请选择定时发布时间'
    return
  }
  if (nextStatus !== 'DRAFT' && !blockingChecksReady.value) {
    error.value = '发布前请先完成右侧检查清单中的必要项目'
    return
  }
  window.clearTimeout(saveTimer)
  saving.value = true
  error.value = ''
  message.value = ''
  try {
    const payload = {
      ...form,
      status: nextStatus,
      scheduledAt: nextStatus === 'SCHEDULED' ? form.scheduledAt : null
    }
    const post = props.id
      ? await updatePost(props.id, payload)
      : await createPost(payload)
    try {
      localStorage.removeItem(storageKey.value)
    } catch {
      // A successful article save must not be reported as failed because local cleanup failed.
    }
    dirty.value = false
    void draftSavePromise
      .then(() => deleteEditorDraft(draftKey.value))
      .catch(() => {
        // Draft cleanup is best effort; retrying the article save could create duplicate posts.
      })
    if (post.status === 'PUBLISHED') {
      router.push(`/posts/${encodeURIComponent(post.slug || post.id)}`)
    } else {
      router.push('/admin/posts')
    }
  } catch (err) {
    error.value = err.message
  } finally {
    saving.value = false
  }
}

async function restoreRevision(revision) {
  if (!window.confirm(`恢复 ${formatRevisionTime(revision.createdAt)} 的版本？当前内容会先保存到历史记录。`)) {
    return
  }
  restoringRevision.value = revision.id
  error.value = ''
  try {
    const post = await restorePostRevision(props.id, revision.id)
    assignForm(post)
    dirty.value = true
    message.value = '历史版本已恢复，请检查后保存。'
    if (!await loadRevisions()) {
      message.value = '历史版本已恢复；版本列表暂时无法刷新。'
    }
  } catch (err) {
    error.value = err.message
  } finally {
    restoringRevision.value = null
  }
}

function toDateTimeLocal(value) {
  return value ? String(value).slice(0, 16) : ''
}

function formatSavedTime(value) {
  return new Date(value).toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })
}

function formatRevisionTime(value) {
  return new Date(value).toLocaleString('zh-CN', { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit' })
}
</script>

<template>
  <section class="editor-page">
    <div class="admin-title-row">
      <div class="page-heading compact">
        <p>{{ id ? 'Edit Post' : 'New Post' }}</p>
        <h1>{{ id ? '编辑文章' : '新建文章' }}</h1>
      </div>
      <RouterLink class="ghost-link" to="/admin/posts"><ArrowLeft :size="17" />返回文章列表</RouterLink>
    </div>

    <section v-if="loading" class="state">正在加载文章...</section>
    <section v-else-if="loadError" class="state error" role="alert">
      <span>{{ loadError }}</span>
      <button type="button" class="plain-button" @click="loadEditor">重新加载</button>
    </section>

    <form v-else class="editor-workspace" @submit.prevent="submit(form.status)">
      <div class="editor-command-bar">
        <div class="publish-modes" role="group" aria-label="发布状态">
          <button type="button" :class="{ active: form.status === 'DRAFT' }" :aria-pressed="form.status === 'DRAFT'" @click="selectStatus('DRAFT')">草稿</button>
          <button type="button" :class="{ active: form.status === 'PUBLISHED' }" :aria-pressed="form.status === 'PUBLISHED'" @click="selectStatus('PUBLISHED')">立即发布</button>
          <button type="button" :class="{ active: form.status === 'SCHEDULED' }" :aria-pressed="form.status === 'SCHEDULED'" @click="selectStatus('SCHEDULED')">定时发布</button>
        </div>

        <label v-if="form.status === 'SCHEDULED'" class="schedule-field">
          发布时间
          <input v-model="form.scheduledAt" type="datetime-local" required />
        </label>

        <div class="editor-save-actions" aria-live="polite">
          <span v-if="serverSavedAt">云端保存于 {{ formatSavedTime(serverSavedAt) }}</span>
          <span v-else-if="localSavedAt">本地保存于 {{ formatSavedTime(localSavedAt) }}</span>
          <button type="submit" :disabled="saving || uploadingCover || uploadingImage">
            <Save :size="17" />
            {{ saving ? '保存中...' : submitLabel }}
          </button>
        </div>
      </div>

      <div v-if="pendingDraft" class="draft-recovery">
        <span>发现较新的{{ pendingDraft.source === 'server' ? '云端' : '本地' }}草稿</span>
        <button type="button" class="plain-button" @click="restoreLocalDraft">恢复</button>
        <button type="button" class="text-button" @click="discardLocalDraft">忽略</button>
      </div>

      <div class="editor-grid">
        <div class="editor-fields">
          <label>
            标题
            <input v-model.trim="form.title" required maxlength="120" />
            <span class="field-counter">{{ form.title.length }}/120</span>
          </label>

          <label>
            摘要
            <textarea v-model.trim="form.summary" required maxlength="240" rows="3"></textarea>
            <span class="field-counter">{{ form.summary.length }}/240</span>
          </label>

          <label>
            固定链接
            <input v-model.trim="form.slug" maxlength="160" placeholder="留空时根据标题自动生成" />
          </label>

          <div class="form-row">
            <label>
              作者
              <input v-model.trim="form.author" required maxlength="40" />
            </label>

            <label>
              分类
              <input v-model.trim="form.category" required maxlength="40" />
            </label>
          </div>

          <label>
            标签
            <input v-model.trim="form.tags" maxlength="200" placeholder="多个标签用逗号分隔" />
          </label>

          <div class="cover-editor">
            <label>
              封面地址（必填）
              <input v-model.trim="form.coverImageUrl" required maxlength="500" placeholder="/api/uploads/covers/..." aria-required="true" />
            </label>
            <label class="file-picker secondary-upload">
              <Upload :size="16" />
              {{ uploadingCover ? '正在上传...' : '上传封面' }}
              <input type="file" accept="image/jpeg,image/png,image/webp,image/gif" :disabled="uploadingCover" @change="handleCoverChange" />
            </label>
            <img v-if="form.coverImageUrl" class="cover-preview" :src="form.coverImageUrl" alt="文章封面预览" />
          </div>

          <div class="content-field">
            <span class="field-label-row">
              <span>正文</span>
              <label class="inline-upload">
                <ImagePlus :size="16" />
                {{ uploadingImage ? '上传中...' : '插入图片' }}
                <input type="file" accept="image/jpeg,image/png,image/webp,image/gif" :disabled="uploadingImage" @change="handleContentImage" />
              </label>
            </span>
            <textarea ref="contentInput" v-model="form.content" required rows="24" spellcheck="false" aria-label="正文"></textarea>
          </div>

          <label class="checkbox-line">
            <input v-model="form.featured" type="checkbox" />
            <span>精选文章</span>
          </label>

          <p v-if="error" class="form-error" role="alert">{{ error }}</p>
          <p v-if="message" class="success-message" aria-live="polite">{{ message }}</p>
        </div>

        <aside class="preview-pane">
          <div class="preview-heading">
            <h2>文章预览</h2>
            <span>{{ form.content.length }} 字符</span>
          </div>
          <div v-if="form.content" class="markdown-body" v-html="preview"></div>
          <p v-else>正文会显示在这里。</p>

          <section class="publish-checklist" aria-labelledby="publish-checklist-title">
            <div class="preview-heading"><h2 id="publish-checklist-title">发布检查</h2><span>{{ publishChecks.filter((item) => item.ready).length }}/{{ publishChecks.length }}</span></div>
            <ul>
              <li v-for="item in publishChecks" :key="item.label" :class="{ ready: item.ready }">
                <CheckCircle2 v-if="item.ready" :size="16" />
                <AlertCircle v-else :size="16" />
                <div><strong>{{ item.label }}<small v-if="item.blocking">必要</small></strong><span>{{ item.detail }}</span></div>
              </li>
            </ul>
          </section>

          <section class="search-preview" aria-labelledby="search-preview-title">
            <div class="preview-heading"><h2 id="search-preview-title">搜索与分享预览</h2></div>
            <article>
              <span>cunyu.xyz/posts/{{ previewSlug }}</span>
              <strong>{{ form.title || '文章标题会显示在这里' }}</strong>
              <p>{{ form.summary || '文章摘要会显示在搜索结果和社交分享卡片中。' }}</p>
            </article>
          </section>

          <section v-if="id" class="revision-panel">
            <h2><History :size="16" />版本历史</h2>
            <p v-if="revisionsLoading && revisions.length === 0">正在加载版本历史...</p>
            <p v-else-if="revisions.length === 0 && !revisionLoadError">保存修改后会在这里留下历史版本。</p>
            <article v-for="revision in revisions" :key="revision.id">
              <div>
                <strong>{{ revision.title }}</strong>
                <span>{{ revision.editorName }} · {{ formatRevisionTime(revision.createdAt) }}</span>
              </div>
              <button type="button" class="plain-button" :disabled="restoringRevision === revision.id" @click="restoreRevision(revision)">
                <RotateCcw :size="14" />恢复
              </button>
            </article>
            <p v-if="revisionMeta && revisionMeta.totalElements > 0" class="revision-count">
              已显示 {{ revisions.length }} / {{ revisionMeta.totalElements }} 个版本
            </p>
            <p v-if="revisionLoadError" class="inline-load-error" role="alert">
              {{ revisionLoadError }}
              <button type="button" class="text-button" @click="loadRevisions(failedRevisionPage, failedRevisionPage > 0)">重试</button>
            </p>
            <button
              v-if="revisionMeta && !revisionMeta.last && !revisionLoadError"
              type="button"
              class="load-more"
              :disabled="revisionsLoadingMore"
              @click="loadRevisions(revisionMeta.page + 1, true)"
            >
              {{ revisionsLoadingMore ? '正在加载...' : '加载更早版本' }}
            </button>
          </section>
        </aside>
      </div>
    </form>
  </section>
</template>
