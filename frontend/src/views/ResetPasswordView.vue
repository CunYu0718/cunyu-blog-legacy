<script setup>
import { computed, reactive, ref } from 'vue'
import { ArrowRight, KeyRound } from 'lucide-vue-next'
import { useRoute } from 'vue-router'
import { resetPassword } from '../api/auth'

const route = useRoute()
const loading = ref(false)
const error = ref('')
const complete = ref(false)
const token = computed(() => typeof route.query.token === 'string' ? route.query.token : '')
const form = reactive({ password: '', confirmPassword: '' })

async function submit() {
  error.value = ''
  if (!token.value) {
    error.value = '重置链接不完整，请重新申请。'
    return
  }
  if (form.password !== form.confirmPassword) {
    error.value = '两次输入的密码不一致'
    return
  }
  loading.value = true
  try {
    await resetPassword(token.value, form.password)
    complete.value = true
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
      <div><p>Secure Account</p><strong>设置一个新的强密码，已有登录会话将全部退出。</strong></div>
    </aside>
    <div class="auth-card">
      <span class="auth-icon"><KeyRound :size="24" /></span>
      <div class="page-heading compact"><p>Password Reset</p><h1>设置新密码</h1></div>
      <div v-if="complete" class="auth-result" aria-live="polite">
        <p>密码已经更新，请使用新密码重新登录。</p>
        <RouterLink class="primary-link" to="/login">前往登录</RouterLink>
      </div>
      <form v-else class="auth-form" @submit.prevent="submit">
        <label>新密码<input v-model="form.password" type="password" required minlength="10" maxlength="80" autocomplete="new-password" /></label>
        <label>确认新密码<input v-model="form.confirmPassword" type="password" required minlength="10" maxlength="80" autocomplete="new-password" /></label>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <button type="submit" :disabled="loading || !token">{{ loading ? '保存中...' : '更新密码' }}<ArrowRight :size="18" /></button>
        <p class="auth-switch"><RouterLink to="/forgot-password">重新申请链接</RouterLink></p>
      </form>
    </div>
  </section>
</template>
