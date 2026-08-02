<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ArrowRight, MailCheck } from 'lucide-vue-next'
import { useRoute } from 'vue-router'
import { requestEmailVerification } from '../api/auth'
import { getSiteCapabilities } from '../api/site'

const route = useRoute()
const loading = ref(false)
const error = ref('')
const sent = ref(false)
const available = ref(null)
const form = reactive({
  email: typeof route.query.email === 'string' ? route.query.email : '',
  website: ''
})

onMounted(async () => {
  try {
    available.value = Boolean((await getSiteCapabilities()).accountEmailEnabled)
  } catch {
    available.value = false
    error.value = '暂时无法确认邮件服务状态，请稍后重试'
  }
})

async function submit() {
  if (!available.value) return
  loading.value = true
  error.value = ''
  try {
    await requestEmailVerification(form.email, form.website)
    sent.value = true
  } catch (err) {
    error.value = err.message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="auth-page compact-auth-page">
    <aside class="auth-visual">
      <img src="/images/hero-workspace.jpg" alt="摆有笔记本电脑和学习笔记的木质工作台" fetchpriority="high" />
      <div><p>Email Verification</p><strong>验证注册邮箱，保护账号并启用密码找回。</strong></div>
    </aside>
    <div class="auth-card">
      <span class="auth-icon"><MailCheck :size="24" /></span>
      <div class="page-heading compact"><p>Resend Email</p><h1>重新发送验证邮件</h1></div>
      <div v-if="available === null" class="auth-result" aria-live="polite">
        <p>正在确认邮件服务状态...</p>
      </div>
      <div v-else-if="!available" class="auth-result" aria-live="polite">
        <p>当前暂未开放验证邮件，请稍后再试。</p>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <RouterLink class="primary-link" to="/login">返回登录</RouterLink>
      </div>
      <div v-else-if="sent" class="auth-result" aria-live="polite">
        <p>如果该邮箱对应尚未验证的账号，我们会发送一封新的验证邮件。链接将在 24 小时后失效。</p>
        <RouterLink class="primary-link" to="/login">返回登录</RouterLink>
      </div>
      <form v-else class="auth-form" @submit.prevent="submit">
        <label>注册邮箱<input v-model.trim="form.email" type="email" required maxlength="120" autocomplete="email" /></label>
        <label class="honeypot-field" aria-hidden="true">网站<input v-model="form.website" tabindex="-1" autocomplete="off" /></label>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <button type="submit" :disabled="loading">{{ loading ? '发送中...' : '发送验证邮件' }}<ArrowRight :size="18" /></button>
        <p class="auth-switch"><RouterLink to="/login">返回登录</RouterLink></p>
      </form>
    </div>
  </section>
</template>
