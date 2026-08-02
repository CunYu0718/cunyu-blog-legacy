<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { BookmarkCheck, Download, MailCheck, Save, Trash2, UserRound } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { deleteAccount, getAccountExport, listBookmarks, updateProfile } from '../api/account'
import { setPostBookmarked } from '../api/posts'
import { getSiteCapabilities } from '../api/site'
import { sendEmailVerification } from '../api/auth'
import { authState, clearSession, refreshUser } from '../stores/auth'
import ProfileSettingsView from './ProfileSettingsView.vue'

const router = useRouter()
const bookmarks = ref([])
const bookmarkMeta = ref(null)
const loadingBookmarks = ref(true)
const loadingMoreBookmarks = ref(false)
const bookmarkLoadError = ref('')
const bookmarkAppendError = ref('')
const saving = ref(false)
const sendingVerification = ref(false)
const exporting = ref(false)
const error = ref('')
const message = ref('')
const capabilities = ref(null)
const deletePassword = ref('')
const form = reactive({ displayName: '', email: '' })
const hasMoreBookmarks = computed(() => bookmarkMeta.value && !bookmarkMeta.value.last)

onMounted(async () => {
  form.displayName = authState.user?.displayName || ''
  form.email = authState.user?.email || ''
  await Promise.all([loadBookmarks(), loadCapabilities()])
})

async function loadCapabilities() {
  try {
    capabilities.value = await getSiteCapabilities()
  } catch {
    capabilities.value = { accountEmailEnabled: false }
  }
}

async function saveProfile() {
  saving.value = true
  error.value = ''
  message.value = ''
  try {
    const user = await updateProfile(form)
    refreshUser(user)
    message.value = '个人资料已更新。'
  } catch (err) {
    error.value = err.message
  } finally {
    saving.value = false
  }
}

async function loadBookmarks({ append = false } = {}) {
  append ? (loadingMoreBookmarks.value = true) : (loadingBookmarks.value = true)
  if (append) {
    bookmarkAppendError.value = ''
  } else {
    bookmarkLoadError.value = ''
  }
  try {
    const nextPage = append ? (bookmarkMeta.value?.page ?? -1) + 1 : 0
    const result = await listBookmarks(nextPage)
    bookmarks.value = append ? [...bookmarks.value, ...result.content] : result.content
    bookmarkMeta.value = result
  } catch (err) {
    if (append) {
      bookmarkAppendError.value = err.message
    } else {
      bookmarkLoadError.value = err.message
    }
  } finally {
    loadingBookmarks.value = false
    loadingMoreBookmarks.value = false
  }
}

async function resendVerification() {
  sendingVerification.value = true
  error.value = ''
  message.value = ''
  try {
    await sendEmailVerification()
    message.value = '如果账号邮箱尚未验证，验证邮件已经发送。'
  } catch (err) {
    error.value = err.message
  } finally {
    sendingVerification.value = false
  }
}

async function removeBookmark(item) {
  error.value = ''
  try {
    await setPostBookmarked(item.post.id, false)
    bookmarks.value = bookmarks.value.filter((value) => value.post.id !== item.post.id)
  } catch (err) {
    error.value = err.message
  }
}

async function removeAccount() {
  if (!window.confirm('确定永久注销账号吗？收藏和点赞将被删除，旧版本的历史评论数据会匿名保留。')) return
  error.value = ''
  try {
    await deleteAccount(deletePassword.value)
    clearSession()
    router.push('/')
  } catch (err) {
    error.value = err.message
  }
}

async function downloadData() {
  exporting.value = true
  error.value = ''
  try {
    const data = await getAccountExport()
    const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `murasame-blog-data-${new Date().toISOString().slice(0, 10)}.json`
    link.click()
    URL.revokeObjectURL(url)
    message.value = '账号数据已导出。'
  } catch (err) {
    error.value = err.message
  } finally {
    exporting.value = false
  }
}

function postPath(post) {
  return `/posts/${encodeURIComponent(post.slug || post.id)}`
}
</script>

<template>
  <section class="account-page">
    <div class="page-heading"><p>Member Center</p><h1>个人中心</h1><span>管理资料、安全设置和收藏文章。</span></div>
    <p v-if="error" class="form-error global-message" role="alert">{{ error }}</p>
    <p v-if="message" class="success-message global-message" aria-live="polite">{{ message }}</p>

    <section v-if="!authState.user?.emailVerified && capabilities?.accountEmailEnabled" class="email-verification-banner">
      <div><MailCheck :size="19" /><span><strong>验证邮箱</strong><small>验证后可使用密码找回，修改邮箱后需要重新验证。</small></span></div>
      <button type="button" class="plain-button" :disabled="sendingVerification" @click="resendVerification">{{ sendingVerification ? '发送中...' : '发送验证邮件' }}</button>
    </section>
    <section v-else-if="!authState.user?.emailVerified && capabilities" class="email-verification-banner is-disabled">
      <div><MailCheck :size="19" /><span><strong>账号邮件暂未开放</strong><small>当前不能发送验证或找回邮件，请妥善保管密码。</small></span></div>
    </section>

    <section class="account-grid">
      <form class="admin-panel account-profile" @submit.prevent="saveProfile">
        <h2><UserRound :size="18" />个人资料</h2>
        <label>用户名<input :value="authState.user?.username" disabled /></label>
        <label>显示昵称<input v-model.trim="form.displayName" required maxlength="60" autocomplete="name" /></label>
        <label>邮箱<input v-model.trim="form.email" type="email" required maxlength="120" autocomplete="email" /><small>仅用于账号安全和你主动开启的邮件服务，不会公开。</small></label>
        <button type="submit" :disabled="saving"><Save :size="16" />{{ saving ? '保存中...' : '保存资料' }}</button>
      </form>

      <section class="admin-panel bookmark-panel">
        <h2><BookmarkCheck :size="18" />我的收藏</h2>
        <p v-if="loadingBookmarks" class="state">正在加载收藏...</p>
        <div v-else-if="bookmarkLoadError" class="state error" role="alert">
          <span>{{ bookmarkLoadError }}</span>
          <button type="button" class="plain-button" @click="loadBookmarks()">重新加载</button>
        </div>
        <p v-else-if="bookmarks.length === 0" class="empty-state">还没有收藏文章。</p>
        <article v-for="item in bookmarks" :key="item.post.id" class="bookmark-row">
          <RouterLink :to="postPath(item.post)"><span>{{ item.post.category || 'Notes' }}</span><strong>{{ item.post.title }}</strong><small>{{ item.post.summary }}</small></RouterLink>
          <button type="button" class="plain-button" aria-label="取消收藏" @click="removeBookmark(item)"><Trash2 :size="15" />取消收藏</button>
        </article>
        <button v-if="hasMoreBookmarks" type="button" class="load-more" :disabled="loadingMoreBookmarks" @click="loadBookmarks({ append: true })">{{ loadingMoreBookmarks ? '正在加载...' : '加载更多收藏' }}</button>
        <p v-if="bookmarkAppendError" class="inline-load-error" role="alert">
          {{ bookmarkAppendError }}
          <button type="button" class="text-button" @click="loadBookmarks({ append: true })">重试</button>
        </p>
      </section>
    </section>

    <ProfileSettingsView embedded />

    <section class="admin-panel account-data-panel">
      <div><h2>我的数据</h2><p>下载账号资料、旧版本历史评论数据、点赞、收藏和当前会话的 JSON 副本。</p></div>
      <button type="button" class="plain-button" :disabled="exporting" @click="downloadData"><Download :size="16" />{{ exporting ? '导出中...' : '导出数据' }}</button>
    </section>

    <section v-if="authState.user?.role === 'USER'" class="admin-panel account-danger-zone">
      <div><h2>注销账号</h2><p>注销后收藏、点赞和登录会话会删除，旧版本的历史评论数据将匿名保留。</p></div>
      <form @submit.prevent="removeAccount"><label>输入当前密码确认<input v-model="deletePassword" type="password" required autocomplete="current-password" /></label><button type="submit" class="danger-button"><Trash2 :size="16" />永久注销</button></form>
    </section>
  </section>
</template>
