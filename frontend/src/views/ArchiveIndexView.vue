<script setup>
import { computed, onMounted, ref } from 'vue'
import { Archive, CalendarDays } from 'lucide-vue-next'
import { listArchivePeriods } from '../api/posts'

const periods = ref([])
const loading = ref(true)
const error = ref('')

const years = computed(() => {
  const grouped = new Map()
  periods.value.forEach((period) => {
    if (!grouped.has(period.year)) grouped.set(period.year, [])
    grouped.get(period.year).push(period)
  })
  return [...grouped.entries()].map(([year, months]) => ({
    year,
    months,
    postCount: months.reduce((sum, period) => sum + period.postCount, 0)
  }))
})

onMounted(loadPeriods)

async function loadPeriods() {
  loading.value = true
  error.value = ''
  try {
    periods.value = await listArchivePeriods()
  } catch (err) {
    error.value = err.message
  } finally {
    loading.value = false
  }
}

function monthLabel(month) {
  return `${String(month).padStart(2, '0')} 月`
}
</script>

<template>
  <section class="archive-index page-surface">
    <header class="page-heading archive-heading">
      <p>Writing Archive</p>
      <h1><Archive :size="30" />文章归档</h1>
      <span>沿着时间线，重新浏览每一次计算机学习、排障与实践记录。</span>
    </header>

    <section v-if="loading" class="state" aria-live="polite">正在整理文章时间线...</section>
    <section v-else-if="error" class="state error" role="alert">
      <span>{{ error }}</span>
      <button type="button" class="plain-button" @click="loadPeriods">重新加载</button>
    </section>
    <section v-else-if="years.length === 0" class="state">还没有可归档的文章。</section>
    <div v-else class="archive-timeline">
      <section v-for="group in years" :key="group.year" class="archive-year">
        <header><strong>{{ group.year }}</strong><span>{{ group.postCount }} 篇文章</span></header>
        <div class="archive-month-grid">
          <RouterLink
            v-for="period in group.months"
            :key="`${period.year}-${period.month}`"
            :to="{ name: 'period-archive', params: { year: period.year, month: period.month } }"
          >
            <CalendarDays :size="18" />
            <span>{{ monthLabel(period.month) }}</span>
            <strong>{{ period.postCount }} 篇</strong>
          </RouterLink>
        </div>
      </section>
    </div>
  </section>
</template>
