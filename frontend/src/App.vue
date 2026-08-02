<script setup>
import { computed, nextTick, ref, watch } from 'vue'
import { Archive, BookOpen, CircleUserRound, Cpu, LayoutDashboard, LogIn, LogOut, Menu, Moon, PenLine, Sun, UserPlus, X } from 'lucide-vue-next'
import { useRoute, useRouter } from 'vue-router'
import { logout as logoutRequest } from './api/auth'
import { authState, canWrite, clearSession, isAuthenticated, isStaff } from './stores/auth'
import { applyThemePreference, resolveInitialDarkMode } from './utils/theme'

const router = useRouter()
const route = useRoute()
const isAdminRoute = computed(() => route.path.startsWith('/admin'))
const isHomeRoute = computed(() => route.path === '/')
const mobileNavOpen = ref(false)
const mobileMenuButton = ref(null)
const darkMode = ref(resolveInitialDarkMode())

watch(darkMode, (enabled) => {
  applyThemePreference(enabled)
}, { immediate: true })

watch(() => route.fullPath, () => {
  mobileNavOpen.value = false
})

async function closeMobileNav() {
  if (!mobileNavOpen.value) return
  mobileNavOpen.value = false
  await nextTick()
  mobileMenuButton.value?.focus()
}

async function handleLogout() {
  try {
    await logoutRequest()
  } catch {
    // Local logout should still work if the server token is already invalid.
  } finally {
    clearSession()
    router.push('/')
  }
}
</script>

<template>
  <div class="app-shell">
    <a class="skip-link" href="#main-content">跳到主要内容</a>
    <header class="site-header" :class="{ 'admin-header': isAdminRoute, 'home-header': isHomeRoute }" @keydown.esc="closeMobileNav">
      <RouterLink class="brand" to="/">
        <span class="brand-mark"><Cpu :size="22" :stroke-width="1.8" /></span>
        <span class="brand-copy">
          <strong>村雨 · 计算机学习手记</strong>
          <small>Linux · Code · Network</small>
        </span>
      </RouterLink>

      <button
        v-if="!isAdminRoute"
        ref="mobileMenuButton"
        type="button"
        class="mobile-menu-button"
        :aria-expanded="mobileNavOpen"
        aria-controls="public-navigation"
        :aria-label="mobileNavOpen ? '关闭导航菜单' : '打开导航菜单'"
        @click="mobileNavOpen = !mobileNavOpen"
      >
        <X v-if="mobileNavOpen" :size="21" />
        <Menu v-else :size="21" />
      </button>

      <nav v-if="!isAdminRoute" id="public-navigation" class="public-nav" :class="{ open: mobileNavOpen }">
        <RouterLink to="/">文章</RouterLink>
        <RouterLink class="nav-with-icon" to="/archives"><Archive :size="16" />归档</RouterLink>
        <RouterLink to="/about">关于</RouterLink>
        <RouterLink v-if="isStaff" class="nav-with-icon" to="/admin">
          <LayoutDashboard :size="17" />后台
        </RouterLink>
        <RouterLink v-if="isAuthenticated && !isStaff" class="nav-with-icon" to="/account">
          <CircleUserRound :size="17" />个人中心
        </RouterLink>
        <RouterLink v-if="!isAuthenticated" class="nav-with-icon register-nav" to="/register">
          <UserPlus :size="17" />注册
        </RouterLink>
        <RouterLink v-if="!isAuthenticated" class="header-action" to="/login">
          <LogIn :size="17" />登录
        </RouterLink>
        <button v-else type="button" class="nav-user" @click="handleLogout">
          <LogOut :size="16" />{{ authState.user.displayName }}
        </button>
        <button type="button" class="nav-user theme-toggle" :title="darkMode ? '切换到浅色模式' : '切换到深色模式'" :aria-label="darkMode ? '切换到浅色模式' : '切换到深色模式'" @click="darkMode = !darkMode"><Sun v-if="darkMode" :size="17" /><Moon v-else :size="17" /></button>
      </nav>

      <nav v-else class="admin-top-actions">
        <RouterLink class="nav-with-icon" to="/">
          <BookOpen :size="17" />查看学习手记
        </RouterLink>
        <RouterLink v-if="canWrite" class="header-action" to="/admin/posts/new">
          <PenLine :size="17" />新建文章
        </RouterLink>
        <button type="button" class="nav-user" title="退出登录" @click="handleLogout">
          <LogOut :size="16" />退出
        </button>
        <button type="button" class="nav-user theme-toggle" :title="darkMode ? '切换到浅色模式' : '切换到深色模式'" :aria-label="darkMode ? '切换到浅色模式' : '切换到深色模式'" @click="darkMode = !darkMode"><Sun v-if="darkMode" :size="17" /><Moon v-else :size="17" /></button>
      </nav>
    </header>

    <main id="main-content" :class="{ 'admin-main': isAdminRoute, 'home-main': isHomeRoute }" tabindex="-1">
      <RouterView />
    </main>

    <footer class="site-footer">
      <a href="/rss.xml" target="_blank" rel="alternate noopener noreferrer">RSS</a>
      <span aria-hidden="true">·</span>
        <RouterLink to="/archives">学习归档</RouterLink>
      <span aria-hidden="true">·</span>
      <RouterLink to="/privacy">隐私说明</RouterLink>
      <span aria-hidden="true">·</span>
      <a href="https://beian.miit.gov.cn/" target="_blank" rel="noopener noreferrer">
        浙ICP备2026059706号-1
      </a>
    </footer>
  </div>
</template>
