<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ArrowRight, LockKeyhole } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { login } from '../api/auth'
import { getSiteCapabilities } from '../api/site'
import { setSession } from '../stores/auth'

const router = useRouter()
const route = useRoute()
const error = ref('')
const loading = ref(false)
const capabilities = ref(null)
const form = reactive({
  username: '',
  password: '',
  otp: ''
})

onMounted(async () => {
  try {
    capabilities.value = await getSiteCapabilities()
  } catch {
    capabilities.value = { accountEmailEnabled: false }
  }
})

async function submit() {
  loading.value = true
  error.value = ''
  try {
    const session = await login(form)
    setSession(session)
    const staff = ['ADMIN', 'EDITOR', 'VIEWER'].includes(session.user.role)
    router.push(route.query.redirect || (staff ? '/admin' : '/account'))
  } catch (err) {
    error.value = err.message
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <section class="auth-page">
    <aside class="auth-visual">
      <img src="/images/hero-anime-blue.jpg" alt="蓝色夜景中使用电脑的二次元少女" fetchpriority="high" />
      <div>
        <p>Murasame Blog</p>
        <strong>在安静的雨夜，把想法写成可以抵达的远方。</strong>
      </div>
    </aside>
    <div class="auth-card">
      <span class="auth-icon"><LockKeyhole :size="24" /></span>
      <div class="page-heading compact">
        <p>Account Login</p>
        <h1>登录账号</h1>
      </div>

      <form class="auth-form" @submit.prevent="submit">
        <label>
          用户名
          <input v-model.trim="form.username" required maxlength="40" autocomplete="username" />
        </label>

        <label>
          密码
          <input v-model="form.password" type="password" required autocomplete="current-password" />
        </label>

        <label>
          动态验证码或恢复码 <small>已启用二步验证时填写六位验证码，设备不可用时填写恢复码</small>
          <input v-model.trim="form.otp" maxlength="20" autocomplete="one-time-code" placeholder="123456 或 ABCDE-FGHIJ" />
        </label>

        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <button type="submit" :disabled="loading">{{ loading ? '登录中...' : '登录' }}<ArrowRight :size="18" /></button>
        <p v-if="capabilities?.accountEmailEnabled" class="auth-switch"><RouterLink to="/forgot-password">忘记密码？</RouterLink></p>
        <p v-else-if="capabilities" class="auth-switch">当前暂未开放邮件找回，请妥善保管密码。</p>
        <p class="auth-switch">还没有账号？<RouterLink to="/register">立即注册</RouterLink></p>
      </form>
    </div>
  </section>
</template>
