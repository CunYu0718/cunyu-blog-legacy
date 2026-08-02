<script setup>
import { onMounted, ref } from 'vue'
import { CheckCircle2, Mail, XCircle } from 'lucide-vue-next'
import { useRoute } from 'vue-router'
import { confirmNewsletter, unsubscribeNewsletter } from '../api/subscriptions'

const route = useRoute()
const state = ref('loading')
const title = ref('正在处理订阅请求')
const message = ref('请稍候...')

onMounted(async () => {
  const confirmToken = typeof route.query.confirm === 'string' ? route.query.confirm : ''
  const unsubscribeToken = typeof route.query.unsubscribe === 'string' ? route.query.unsubscribe : ''
  try {
    if (confirmToken) {
      await confirmNewsletter(confirmToken)
      state.value = 'success'
      title.value = '订阅已确认'
      message.value = '以后有新文章发布时，你会收到一封简短通知。'
      return
    }
    if (unsubscribeToken) {
      await unsubscribeNewsletter(unsubscribeToken)
      state.value = 'success'
      title.value = '已经退订'
      message.value = '这个邮箱不会再收到新文章通知。以后仍可重新订阅。'
      return
    }
    throw new Error('链接缺少订阅令牌')
  } catch (err) {
    state.value = 'error'
    title.value = '链接无法使用'
    message.value = err.message
  }
})
</script>

<template>
  <section class="subscription-result auth-page single-card-page">
    <div class="auth-card">
      <span class="auth-icon"><Mail v-if="state === 'loading'" :size="25" /><CheckCircle2 v-else-if="state === 'success'" :size="25" /><XCircle v-else :size="25" /></span>
      <div class="page-heading compact"><p>Email Subscription</p><h1>{{ title }}</h1><span>{{ message }}</span></div>
      <RouterLink class="primary-link" to="/">返回文章首页</RouterLink>
    </div>
  </section>
</template>
