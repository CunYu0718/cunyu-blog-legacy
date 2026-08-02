<script setup>
import { computed } from 'vue'
import { ClipboardList, FileText, LayoutDashboard, MessageSquare, ShieldCheck, Tags, Users } from 'lucide-vue-next'
import { authState, canWrite, isAdmin } from '../stores/auth'

const navItems = computed(() => [
  { to: '/admin', label: '工作台', icon: LayoutDashboard, show: true },
  { to: '/admin/posts', label: '文章', icon: FileText, show: canWrite.value },
  { to: '/admin/taxonomy', label: '分类标签', icon: Tags, show: canWrite.value },
  { to: '/admin/comments', label: '评论', icon: MessageSquare, show: canWrite.value },
  { to: '/admin/users', label: '用户', icon: Users, show: isAdmin.value },
  { to: '/admin/audit', label: '操作审计', icon: ClipboardList, show: isAdmin.value },
  { to: '/admin/security', label: '账号安全', icon: ShieldCheck, show: true }
].filter((item) => item.show))
</script>

<template>
  <section class="admin-shell">
    <aside class="admin-sidebar">
      <p class="admin-sidebar-label">Workspace</p>
      <div class="admin-profile">
        <span class="profile-avatar">{{ authState.user?.displayName?.slice(0, 1) }}</span>
        <span>
          <strong>{{ authState.user?.displayName }}</strong>
          <small>{{ authState.user?.username }} · {{ authState.user?.role }}</small>
        </span>
      </div>

      <nav class="admin-nav">
        <RouterLink
          v-for="item in navItems"
          :key="item.to"
          :to="item.to"
        >
          <component :is="item.icon" :size="18" :stroke-width="1.8" />
          {{ item.label }}
        </RouterLink>
      </nav>
    </aside>

    <div class="admin-content">
      <RouterView />
    </div>
  </section>
</template>
