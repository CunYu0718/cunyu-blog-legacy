<script setup>
import { Home, SearchX } from 'lucide-vue-next'
</script>

<template>
  <section class="not-found-page">
    <SearchX :size="48" :stroke-width="1.4" />
    <p>404</p>
    <h1>这一页被雨声藏起来了</h1>
    <span>地址可能已经改变，或者内容已被移除。</span>
    <RouterLink class="primary-link" to="/"><Home :size="17" />返回文章首页</RouterLink>
  </section>
</template>
