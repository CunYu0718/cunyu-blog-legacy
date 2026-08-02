<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ArrowRight, MailCheck, UserPlus } from 'lucide-vue-next'
import { useRouter } from 'vue-router'
import { registerAccount } from '../api/auth'
import { getSiteCapabilities } from '../api/site'
import { setSession } from '../stores/auth'

const router = useRouter()
const error = ref('')
const loading = ref(false)
const capabilities = ref(null)
const verificationPending = ref(false)
const registeredEmail = ref('')
const form = reactive({
  username: '',
  displayName: '',
  email: '',
  password: '',
  confirmPassword: '',
  website: '',
  acceptedTerms: false
})

onMounted(async () => {
  try {
    capabilities.value = await getSiteCapabilities()
  } catch {
    capabilities.value = { accountEmailEnabled: false }
  }
})

async function submit() {
  error.value = ''
  if (form.password !== form.confirmPassword) {
    error.value = '两次输入的密码不一致'
    return
  }
  loading.value = true
  try {
    const session = await registerAccount({
      username: form.username,
      displayName: form.displayName,
      email: form.email,
      password: form.password,
      website: form.website,
      acceptedTerms: form.acceptedTerms
    })
    if (!session) return
    if (session.verificationRequired) {
      registeredEmail.value = form.email
      verificationPending.value = true
      return
    }
    setSession(session)
    router.push('/account')
  } catch (err) {
    error.value = err.message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="auth-page register-page">
    <aside class="auth-visual">
      <img src="/images/hero-workspace.jpg" alt="摆有笔记本电脑和学习笔记的木质工作台" fetchpriority="high" />
      <div>
        <p>Join CunYu's Learning Notes</p>
        <strong>建立普通读者账号，收藏值得重读的经验，并为有帮助的文章点赞。</strong>
      </div>
    </aside>
    <div class="auth-card">
      <template v-if="verificationPending">
        <span class="auth-icon"><MailCheck :size="24" /></span>
        <div class="page-heading compact"><p>Email Verification</p><h1>查收验证邮件</h1></div>
        <div class="auth-result" aria-live="polite">
          <p>验证邮件已发送到 <strong>{{ registeredEmail }}</strong>。请在 24 小时内打开邮件中的链接，验证成功后再登录。</p>
          <RouterLink class="primary-link" to="/login">完成验证后登录</RouterLink>
          <p class="auth-switch">没有收到？<RouterLink :to="{ name: 'resend-verification', query: { email: registeredEmail } }">重新发送验证邮件</RouterLink></p>
        </div>
      </template>
      <template v-else>
        <span class="auth-icon"><UserPlus :size="24" /></span>
        <div class="page-heading compact"><p>Member Register</p><h1>注册普通用户</h1></div>
        <form class="auth-form" @submit.prevent="submit">
        <div class="form-row">
          <label>用户名<input v-model.trim="form.username" required minlength="3" maxlength="40" pattern="[A-Za-z0-9_]+" autocomplete="username" /><small>仅限字母、数字和下划线</small></label>
          <label>显示昵称<input v-model.trim="form.displayName" required maxlength="60" autocomplete="name" /></label>
        </div>
        <label>邮箱<input v-model.trim="form.email" type="email" required maxlength="120" autocomplete="email" /><small>用于账号识别，不会公开。</small></label>
        <p v-if="capabilities && !capabilities.accountEmailEnabled" class="capability-note">当前暂未开放验证邮件和密码找回，注册后请妥善保存密码。</p>
        <div class="form-row">
          <label>密码<input v-model="form.password" type="password" required minlength="10" maxlength="80" autocomplete="new-password" /></label>
          <label>确认密码<input v-model="form.confirmPassword" type="password" required minlength="10" maxlength="80" autocomplete="new-password" /></label>
        </div>
        <label class="honeypot-field" aria-hidden="true">网站<input v-model="form.website" tabindex="-1" autocomplete="off" /></label>
        <label class="checkbox-line consent-line"><input v-model="form.acceptedTerms" type="checkbox" required /><span>我已阅读并同意<RouterLink to="/privacy" target="_blank" rel="noopener noreferrer">隐私说明</RouterLink></span></label>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <button type="submit" :disabled="loading">{{ loading ? '注册中...' : '注册并登录' }}<ArrowRight :size="18" /></button>
        <p class="auth-switch">已有账号？<RouterLink to="/login">直接登录</RouterLink></p>
        </form>
      </template>
    </div>
  </section>
</template>
