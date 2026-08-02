<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ArrowRight, Mail } from 'lucide-vue-next'
import { requestPasswordReset } from '../api/auth'
import { getSiteCapabilities } from '../api/site'

const loading = ref(false)
const error = ref('')
const sent = ref(false)
const available = ref(null)
const form = reactive({ email: '', website: '' })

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
    await requestPasswordReset(form.email, form.website)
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
      <div><p>Account Recovery</p><strong>重新取得账号访问权，然后继续你的阅读与记录。</strong></div>
    </aside>
    <div class="auth-card">
      <span class="auth-icon"><Mail :size="24" /></span>
      <div class="page-heading compact"><p>Password Reset</p><h1>找回密码</h1></div>
      <div v-if="available === null" class="auth-result" aria-live="polite">
        <p>正在确认邮件服务状态...</p>
      </div>
      <div v-else-if="!available" class="auth-result" aria-live="polite">
        <p>当前暂未开放邮件找回。请使用仍保持登录的设备修改密码，或等待站点启用邮件服务。</p>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <RouterLink class="primary-link" to="/login">返回登录</RouterLink>
      </div>
      <div v-else-if="sent" class="auth-result" aria-live="polite">
        <p>如果该邮箱已注册，我们会发送一封密码重置邮件。链接将在 30 分钟后失效。</p>
        <RouterLink class="primary-link" to="/login">返回登录</RouterLink>
      </div>
      <form v-else class="auth-form" @submit.prevent="submit">
        <label>注册邮箱<input v-model.trim="form.email" type="email" required maxlength="120" autocomplete="email" /></label>
        <label class="honeypot-field" aria-hidden="true">网站<input v-model="form.website" tabindex="-1" autocomplete="off" /></label>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <button type="submit" :disabled="loading">{{ loading ? '提交中...' : '发送重置邮件' }}<ArrowRight :size="18" /></button>
        <p class="auth-switch"><RouterLink to="/login">返回登录</RouterLink></p>
      </form>
    </div>
  </section>
</template>
