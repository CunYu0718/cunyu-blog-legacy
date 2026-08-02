<script setup>
import { onMounted, reactive, ref } from 'vue'
import { Check, Trash2 } from 'lucide-vue-next'
import { deleteCategory, deleteTag, getTaxonomy, renameCategory, renameTag } from '../api/admin'

const taxonomy = ref({ categories: [], tags: [] })
const loading = ref(true)
const loadError = ref('')
const saving = ref(false)
const error = ref('')
const message = ref('')
const categoryEdits = reactive({})
const tagEdits = reactive({})

onMounted(loadTaxonomy)

async function loadTaxonomy() {
  loading.value = true
  loadError.value = ''
  try {
    taxonomy.value = await getTaxonomy()
    taxonomy.value.categories.forEach((item) => {
      categoryEdits[item.name] = item.name
    })
    taxonomy.value.tags.forEach((item) => {
      tagEdits[item.name] = item.name
    })
  } catch (err) {
    loadError.value = err.message
  } finally {
    loading.value = false
  }
}

async function run(action, successText) {
  saving.value = true
  error.value = ''
  message.value = ''
  try {
    taxonomy.value = await action()
    taxonomy.value.categories.forEach((item) => { categoryEdits[item.name] = item.name })
    taxonomy.value.tags.forEach((item) => { tagEdits[item.name] = item.name })
    message.value = successText
  } catch (err) {
    error.value = err.message
  } finally {
    saving.value = false
  }
}

function saveCategory(item) {
  const target = categoryEdits[item.name]?.trim()
  if (!target || target === item.name) {
    return
  }
  run(() => renameCategory(item.name, target), '分类已更新')
}

function removeCategory(item) {
  if (!window.confirm(`确定清理分类「${item.name}」吗？该分类下文章会移到「未分类」。`)) {
    return
  }
  run(() => deleteCategory(item.name), '分类已清理')
}

function saveTag(item) {
  const target = tagEdits[item.name]?.trim()
  if (!target || target === item.name) {
    return
  }
  run(() => renameTag(item.name, target), '标签已更新')
}

function removeTag(item) {
  if (!window.confirm(`确定从所有文章中移除标签「${item.name}」吗？`)) {
    return
  }
  run(() => deleteTag(item.name), '标签已移除')
}
</script>

<template>
  <section class="admin-page">
    <div class="page-heading compact">
      <p>Taxonomy</p>
      <h1>分类标签</h1>
    </div>

    <p v-if="error" class="form-error global-message" role="alert">{{ error }}</p>

    <section v-if="loading" class="state">正在加载分类标签...</section>
    <section v-else-if="loadError" class="state error" role="alert">
      <span>{{ loadError }}</span>
      <button type="button" class="plain-button" @click="loadTaxonomy">重新加载</button>
    </section>

    <section v-else class="taxonomy-layout">
      <section class="admin-panel">
        <h2>分类</h2>
        <div class="management-list">
          <article v-for="item in taxonomy.categories" :key="item.name" class="management-row taxonomy-row">
            <div>
              <strong>{{ item.name }}</strong>
              <span>{{ item.postCount }} 篇文章</span>
            </div>
            <input v-model.trim="categoryEdits[item.name]" maxlength="40" :aria-label="`重命名分类 ${item.name}`" />
            <button type="button" class="plain-button" :disabled="saving" @click="saveCategory(item)"><Check :size="14" />保存</button>
            <button type="button" class="danger-button" :disabled="saving" @click="removeCategory(item)"><Trash2 :size="14" />清理</button>
          </article>
        </div>
      </section>

      <section class="admin-panel">
        <h2>标签</h2>
        <div class="management-list">
          <article v-for="item in taxonomy.tags" :key="item.name" class="management-row taxonomy-row">
            <div>
              <strong>#{{ item.name }}</strong>
              <span>{{ item.postCount }} 篇文章</span>
            </div>
            <input v-model.trim="tagEdits[item.name]" maxlength="40" :aria-label="`重命名标签 ${item.name}`" />
            <button type="button" class="plain-button" :disabled="saving" @click="saveTag(item)"><Check :size="14" />保存</button>
            <button type="button" class="danger-button" :disabled="saving" @click="removeTag(item)"><Trash2 :size="14" />移除</button>
          </article>
        </div>
      </section>
    </section>

    <p v-if="message" class="success-message" aria-live="polite">{{ message }}</p>
  </section>
</template>
