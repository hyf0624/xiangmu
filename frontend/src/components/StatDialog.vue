<script setup>
import { ref, computed, onMounted } from 'vue'
import { apiGet } from '../api'

const emit = defineEmits(['close', 'toast'])

const days = ref(30)
const loading = ref(false)
const people = ref([])
const byDay = ref([])
const grand = ref({ total: 0, people: 0, days: 0 })

async function load() {
  loading.value = true
  try {
    const d = await apiGet('/api/stats?days=' + days.value)
    people.value = d.people || []
    byDay.value = d.days || []
    grand.value = d.grand || { total: 0, people: 0, days: 0 }
  } catch (e) {
    if (!e.unauthorized) emit('toast', '统计失败：' + e.message, true)
  } finally {
    loading.value = false
  }
}

const avgPerPerson = computed(() => {
  const n = grand.value.people || 0
  return n ? grand.value.total / n : 0
})

const maxTotal = computed(() => Math.max(1, ...people.value.map((p) => Number(p.total) || 0)))

function money(v) {
  const n = Number(v) || 0
  return n.toFixed(n % 1 === 0 ? 0 : 2)
}

function prettyDay(d) {
  const dt = new Date(d + 'T00:00:00')
  const wk = '日一二三四五六'[dt.getDay()]
  return `${dt.getMonth() + 1}月${dt.getDate()}日 周${wk}`
}

onMounted(load)
</script>

<template>
  <div class="modal-mask" @click.self="$emit('close')">
    <div class="modal stats-modal">
      <header class="modal-head">
        <span>统计</span>
        <button class="modal-x" aria-label="关闭" @click="$emit('close')">×</button>
      </header>

      <div class="history-filter">
        <label>
          <span>时间范围</span>
          <select v-model.number="days" @change="load">
            <option :value="7">最近 7 天</option>
            <option :value="30">最近 30 天</option>
            <option :value="90">最近 90 天</option>
            <option :value="365">最近一年</option>
            <option :value="3650">全部</option>
          </select>
        </label>
        <button class="primary" :disabled="loading" @click="load">
          {{ loading ? '统计中…' : '刷新' }}
        </button>
      </div>

      <div class="modal-body stats-body">
        <div class="stat-cards">
          <div class="stat-card">
            <span class="sc-label">总金额</span>
            <b class="sc-value">{{ money(grand.total) }} <i>元</i></b>
          </div>
          <div class="stat-card">
            <span class="sc-label">涉及天数</span>
            <b class="sc-value">{{ grand.days }} <i>天</i></b>
          </div>
          <div class="stat-card">
            <span class="sc-label">按人平均</span>
            <b class="sc-value">{{ money(avgPerPerson) }} <i>元</i></b>
          </div>
        </div>

        <p v-if="!people.length" class="history-empty">这段时间还没有点单记录。</p>

        <template v-else>
          <h3 class="stat-title">每个人</h3>
          <table class="stats-table">
            <thead>
              <tr>
                <th class="st-name">姓名</th>
                <th class="st-days">天数</th>
                <th class="st-total">合计</th>
                <th class="st-bar"></th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="p in people" :key="p.name">
                <td class="st-name">{{ p.name }}</td>
                <td class="st-days">{{ p.days }}</td>
                <td class="st-total">{{ money(p.total) }}</td>
                <td class="st-bar">
                  <span class="bar" :style="{ width: Math.max(2, (Number(p.total) / maxTotal) * 100) + '%' }"></span>
                </td>
              </tr>
            </tbody>
            <tfoot>
              <tr>
                <td class="st-name">合计</td>
                <td class="st-days">{{ grand.days }}</td>
                <td class="st-total">{{ money(grand.total) }}</td>
                <td class="st-bar"></td>
              </tr>
            </tfoot>
          </table>

          <h3 class="stat-title">每天</h3>
          <table class="stats-table">
            <thead>
              <tr>
                <th>日期</th>
                <th class="st-days">人数</th>
                <th class="st-total">合计</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="d in byDay" :key="d.day">
                <td>{{ prettyDay(d.day) }}</td>
                <td class="st-days">{{ d.orders }}</td>
                <td class="st-total">{{ money(d.total) }}</td>
              </tr>
            </tbody>
          </table>
        </template>
      </div>
    </div>
  </div>
</template>
