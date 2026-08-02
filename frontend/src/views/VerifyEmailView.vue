<script setup>
import { onMounted, ref } from 'vue'
import { CheckCircle2, MailWarning } from 'lucide-vue-next'
import { useRoute } from 'vue-router'
import { fetchMe, verifyEmail } from '../api/auth'
import { authState, refreshUser } from '../stores/auth'

const route = useRoute()
const loading = ref(true)
const error = ref('')

onMounted(async () => {
  const token = typeof route.query.token === 'string' ? route.query.token : ''
  if (!token) {
    error.value = '验证链接不完整，请重新发送。'
    loading.value = false
    return
  }
  try {
    await verifyEmail(token)
    if (authState.user) {
      refreshUser(await fetchMe())
    }
  } catch (err) {
    error.value = err.message
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <section class="verification-page">
    <span class="auth-icon"><MailWarning v-if="error" :size="24" /><CheckCircle2 v-else :size="24" /></span>
    <p v-if="loading">正在验证邮箱...</p>
    <template v-else-if="error">
      <h1>邮箱验证未完成</h1><p class="form-error">{{ error }}</p>
      <RouterLink class="primary-link" :to="authState.user ? '/account' : '/login'">返回账号页面</RouterLink>
    </template>
    <template v-else>
      <h1>邮箱验证成功</h1><p>现在可以使用密码找回等账号安全功能。</p>
      <RouterLink class="primary-link" :to="authState.user ? '/account' : '/login'">继续</RouterLink>
    </template>
  </section>
</template>
