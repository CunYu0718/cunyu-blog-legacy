<script setup>
import { onMounted, reactive, ref } from 'vue'
import { Power, Trash2, UserPlus } from 'lucide-vue-next'
import { createUser, deleteUser, listUsers, updateUser } from '../api/users'
import { authState } from '../stores/auth'

const users = ref([])
const pageMeta = ref(null)
const loading = ref(true)
const loadError = ref('')
const failedPage = ref(0)
const saving = ref(false)
const busyId = ref(null)
const error = ref('')
let requestSequence = 0
const form = reactive({
  username: '',
  displayName: '',
  email: '',
  password: '',
  role: 'VIEWER',
  enabled: true
})

onMounted(loadUsers)

async function loadUsers(page = pageMeta.value?.page || 0) {
  const sequence = ++requestSequence
  loading.value = true
  loadError.value = ''
  failedPage.value = page
  try {
    const result = await listUsers({ page, size: 12 })
    if (sequence !== requestSequence) return
    if (result.content.length === 0 && page > 0 && result.totalElements > 0) {
      await loadUsers(page - 1)
      return
    }
    users.value = result.content
    pageMeta.value = result
  } catch (err) {
    if (sequence === requestSequence) loadError.value = err.message
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

async function submit() {
  saving.value = true
  error.value = ''
  try {
    await createUser({
      username: form.username,
      displayName: form.displayName,
      email: form.email || null,
      password: form.password,
      role: form.role,
      enabled: form.enabled
    })
    form.username = ''
    form.displayName = ''
    form.email = ''
    form.password = ''
    form.role = 'VIEWER'
    form.enabled = true
    await loadUsers(0)
  } catch (err) {
    error.value = err.message
  } finally {
    saving.value = false
  }
}

async function changeRole(user, role) {
  busyId.value = user.id
  error.value = ''
  try {
    await updateUser(user.id, { role })
    await loadUsers(pageMeta.value?.page || 0)
  } catch (err) {
    error.value = err.message
  } finally {
    busyId.value = null
  }
}

async function toggleEnabled(user) {
  busyId.value = user.id
  error.value = ''
  try {
    await updateUser(user.id, { enabled: !user.enabled })
    await loadUsers(pageMeta.value?.page || 0)
  } catch (err) {
    error.value = err.message
  } finally {
    busyId.value = null
  }
}

async function removeUser(user) {
  if (!window.confirm(`确定删除用户 ${user.username} 吗？`)) {
    return
  }
  busyId.value = user.id
  error.value = ''
  try {
    await deleteUser(user.id)
    await loadUsers(pageMeta.value?.page || 0)
  } catch (err) {
    error.value = err.message
  } finally {
    busyId.value = null
  }
}
</script>

<template>
  <section class="admin-page">
    <div class="page-heading compact">
      <p>Users</p>
      <h1>用户管理</h1>
    </div>

    <section class="user-layout">
      <form class="admin-panel user-form" @submit.prevent="submit">
        <h2>创建用户</h2>
        <label>
          用户名
          <input v-model.trim="form.username" required minlength="3" maxlength="40" />
        </label>
        <label>
          昵称
          <input v-model.trim="form.displayName" required maxlength="60" />
        </label>
        <label>
          邮箱
          <input v-model.trim="form.email" type="email" maxlength="120" />
        </label>
        <label>
          密码
          <input v-model="form.password" type="password" required minlength="10" autocomplete="new-password" />
        </label>
        <label>
          角色
          <select v-model="form.role">
            <option value="ADMIN">管理员</option>
            <option value="EDITOR">编辑</option>
            <option value="VIEWER">只读</option>
            <option value="USER">普通用户</option>
          </select>
        </label>
        <label class="checkbox-line">
          <input v-model="form.enabled" type="checkbox" />
          <span>启用账号</span>
        </label>
        <p v-if="error" class="form-error" role="alert">{{ error }}</p>
        <button type="submit" :disabled="saving"><UserPlus :size="17" />{{ saving ? '创建中...' : '创建用户' }}</button>
      </form>

      <section class="admin-panel">
        <h2>用户列表</h2>
        <section v-if="loading" class="state">正在加载用户...</section>
        <section v-else-if="loadError" class="state error" role="alert">
          <span>{{ loadError }}</span>
          <button type="button" class="plain-button" @click="loadUsers(failedPage)">重新加载</button>
        </section>
        <template v-else>
          <div v-if="users.length === 0" class="empty-state">暂无用户。</div>
          <div v-else class="user-table">
            <article v-for="user in users" :key="user.id" class="user-row">
              <div>
                <strong>{{ user.displayName }}</strong>
                <span>{{ user.username }} · {{ user.email || '未填写邮箱' }}</span>
              </div>
              <select :value="user.role" :aria-label="`修改 ${user.username} 的角色`" :disabled="user.id === authState.user.id || busyId === user.id" @change="changeRole(user, $event.target.value)">
                <option value="ADMIN">管理员</option>
                <option value="EDITOR">编辑</option>
                <option value="VIEWER">只读</option>
                <option value="USER">普通用户</option>
              </select>
              <button type="button" class="plain-button" :disabled="user.id === authState.user.id || busyId === user.id" @click="toggleEnabled(user)">
                <Power :size="15" />
                {{ user.enabled ? '禁用' : '启用' }}
              </button>
              <button
                type="button"
                class="danger-button"
                :disabled="user.id === authState.user.id || busyId === user.id"
                @click="removeUser(user)"
              >
                <Trash2 :size="15" />删除
              </button>
            </article>
          </div>
          <nav v-if="pageMeta && pageMeta.totalPages > 1" class="pagination" aria-label="用户管理分页">
            <button type="button" :disabled="pageMeta.first || loading" @click="loadUsers(pageMeta.page - 1)">上一页</button>
            <span>第 {{ pageMeta.page + 1 }} / {{ pageMeta.totalPages }} 页 · 共 {{ pageMeta.totalElements }} 个账号</span>
            <button type="button" :disabled="pageMeta.last || loading" @click="loadUsers(pageMeta.page + 1)">下一页</button>
          </nav>
        </template>
      </section>
    </section>
  </section>
</template>
