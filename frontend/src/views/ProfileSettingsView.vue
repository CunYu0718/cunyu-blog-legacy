<script setup>
import { onMounted, reactive, ref } from 'vue'
import { Copy, KeyRound, Laptop, ShieldCheck, ShieldOff, Smartphone, Trash2 } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import {
  changePassword, disableTotp, enableTotp, fetchMe, listSessions, revokeSession, setupTotp
} from '../api/auth'
import { authState, clearSession, refreshUser } from '../stores/auth'

defineProps({ embedded: { type: Boolean, default: false } })

const router = useRouter()
const saving = ref(false)
const error = ref('')
const message = ref('')
const sessions = ref([])
const totpSetup = ref(null)
const totpCode = ref('')
const totpPassword = ref('')
const recoveryCodes = ref([])
const disableForm = reactive({ password: '', code: '' })
const form = reactive({ currentPassword: '', newPassword: '', confirmPassword: '' })

onMounted(loadSessions)

async function submitPassword() {
  error.value = ''
  message.value = ''
  if (form.newPassword !== form.confirmPassword) {
    error.value = '两次输入的新密码不一致'
    return
  }
  saving.value = true
  try {
    await changePassword({ currentPassword: form.currentPassword, newPassword: form.newPassword })
    clearSession()
    router.push('/login')
  } catch (err) {
    error.value = err.message
  } finally {
    saving.value = false
  }
}

async function loadSessions() {
  try {
    sessions.value = await listSessions()
  } catch (err) {
    error.value = err.message
  }
}

async function removeSession(session) {
  if (!window.confirm(session.current ? '退出当前会话？' : '撤销这个登录会话？')) return
  error.value = ''
  try {
    await revokeSession(session.id)
    if (session.current) {
      clearSession()
      router.push('/login')
    } else {
      await loadSessions()
    }
  } catch (err) {
    error.value = err.message
  }
}

async function beginTotp() {
  error.value = ''
  try {
    totpSetup.value = await setupTotp(totpPassword.value)
    totpPassword.value = ''
  } catch (err) {
    error.value = err.message
  }
}

async function confirmTotp() {
  error.value = ''
  try {
    const result = await enableTotp(totpCode.value)
    refreshUser(await fetchMe())
    totpSetup.value = null
    totpCode.value = ''
    recoveryCodes.value = result.recoveryCodes || []
    message.value = '二步验证已启用。'
  } catch (err) {
    error.value = err.message
  }
}

async function copyRecoveryCodes() {
  try {
    await navigator.clipboard.writeText(recoveryCodes.value.join('\n'))
    message.value = '恢复码已复制，请保存在安全的位置。'
  } catch {
    message.value = '请手动复制并安全保存恢复码。'
  }
}

async function turnOffTotp() {
  error.value = ''
  try {
    await disableTotp(disableForm.password, disableForm.code)
    refreshUser(await fetchMe())
    disableForm.password = ''
    disableForm.code = ''
    message.value = '二步验证已关闭。'
  } catch (err) {
    error.value = err.message
  }
}

function formatDate(value) {
  return new Date(value).toLocaleString('zh-CN')
}
</script>

<template>
  <section :class="embedded ? 'account-security' : 'admin-page'">
    <div v-if="!embedded" class="page-heading compact"><p>Security</p><h1>账号安全</h1></div>
    <div v-else class="section-heading"><p>Security</p><h2>账号安全</h2></div>
    <p v-if="error" class="form-error global-message" role="alert">{{ error }}</p>
    <p v-if="message" class="success-message global-message" aria-live="polite">{{ message }}</p>

    <div class="security-grid">
      <form class="admin-panel security-form" @submit.prevent="submitPassword">
        <h2><KeyRound :size="17" />修改密码</h2>
        <label>当前密码<input v-model="form.currentPassword" type="password" required autocomplete="current-password" /></label>
        <label>新密码<input v-model="form.newPassword" type="password" required minlength="10" maxlength="80" autocomplete="new-password" /></label>
        <label>确认新密码<input v-model="form.confirmPassword" type="password" required minlength="10" maxlength="80" autocomplete="new-password" /></label>
        <button type="submit" :disabled="saving"><KeyRound :size="17" />{{ saving ? '保存中...' : '修改密码' }}</button>
      </form>

      <section class="admin-panel security-form">
        <h2><Smartphone :size="17" />二步验证</h2>
        <template v-if="!authState.user?.totpEnabled">
          <p>使用身份验证器生成六位动态验证码，保护账号登录。</p>
          <template v-if="!totpSetup">
            <label>当前密码<input v-model="totpPassword" type="password" required autocomplete="current-password" /></label>
            <button type="button" :disabled="!totpPassword" @click="beginTotp"><ShieldCheck :size="17" />验证并开始设置</button>
          </template>
          <template v-else>
            <p>在身份验证器中手动添加下面的密钥：</p>
            <code class="totp-secret">{{ totpSetup.secret }}</code>
            <a :href="totpSetup.provisioningUri">在支持的身份验证器中打开</a>
            <label>六位验证码<input v-model.trim="totpCode" inputmode="numeric" pattern="[0-9]{6}" maxlength="6" required /></label>
            <button type="button" @click="confirmTotp"><ShieldCheck :size="17" />确认并启用</button>
          </template>
        </template>
        <form v-else class="inline-security-form" @submit.prevent="turnOffTotp">
          <p class="security-enabled"><ShieldCheck :size="17" />二步验证已启用</p>
          <label>当前密码<input v-model="disableForm.password" type="password" required /></label>
          <label>动态验证码<input v-model.trim="disableForm.code" inputmode="numeric" pattern="[0-9]{6}" maxlength="6" required /></label>
          <button type="submit" class="danger-button"><ShieldOff :size="17" />关闭二步验证</button>
        </form>
      </section>
    </div>

    <section v-if="recoveryCodes.length" class="admin-panel recovery-code-panel" aria-live="polite">
      <div><h2><ShieldCheck :size="17" />保存恢复码</h2><p>每个恢复码只能使用一次。身份验证器不可用时，可在登录页输入恢复码。</p></div>
      <div class="recovery-code-grid"><code v-for="code in recoveryCodes" :key="code">{{ code }}</code></div>
      <button type="button" class="plain-button" @click="copyRecoveryCodes"><Copy :size="15" />复制全部</button>
    </section>

    <section class="admin-panel session-panel">
      <h2><Laptop :size="17" />登录会话</h2>
      <article v-for="session in sessions" :key="session.id" class="session-row">
        <div><strong>{{ session.current ? '当前设备' : (session.userAgent || '未知设备') }}</strong><span>{{ session.ipAddress || '未知地址' }} · 最近使用 {{ formatDate(session.lastUsedAt || session.createdAt) }}</span></div>
        <button type="button" class="danger-button" @click="removeSession(session)"><Trash2 :size="15" />{{ session.current ? '退出' : '撤销' }}</button>
      </article>
    </section>
  </section>
</template>
