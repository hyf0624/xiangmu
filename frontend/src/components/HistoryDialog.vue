<script setup>
import { ref, onMounted, computed } from 'vue'
import { apiGet } from '../api'

const emit = defineEmits(['close', 'toast'])

const name = ref('')
const days = ref(60)
const loading = ref(false)
const rows = ref([])
const names = ref([])
const loaded = ref(false)

async function search() {
  loading.value = true
  try {
    const q = new URLSearchParams()
    if (name.value.trim()) q.set('name', name.value.trim())
    q.set('days', String(days.value))
    const data = await apiGet('/api/history?' + q.toString())
    rows.value = data.rows || []
    names.value = data.names || []
    loaded.value = true
  } catch (e) {
    if (!e.unauthorized) emit('toast', '查询失败：' + e.message, true)
  } finally {
    loading.value = false
  }
}

function reset() {
  name.value = ''
  days.value = 60
  search()
}

// 按日期分组显示
const grouped = computed(() => {
  const map = new Map()
  rows.value.forEach((r) => {
    if (!map.has(r.biz_day)) map.set(r.biz_day, [])
    map.get(r.biz_day).push(r)
  })
  return [...map.entries()].map(([day, items]) => ({ day, items }))
})

function totalOf(items) {
  return items.reduce((s, x) => s + (Number(x.price) || 0), 0)
}

function prettyDay(d) {
  const dt = new Date(d + 'T00:00:00')
  const wk = '日一二三四五六'[dt.getDay()]
  return `${dt.getMonth() + 1}月${dt.getDate()}日 周${wk}`
}

onMounted(search)
</script>

<template>
  <div class="modal-mask" @click.self="$emit('close')">
    <div class="modal history-modal">
      <header class="modal-head">
        <span>历史点单</span>
        <button class="modal-x" aria-label="关闭" @click="$emit('close')">×</button>
      </header>

      <div class="history-filter">
        <label>
          <span>姓名</span>
          <input v-model="name" list="history-names" placeholder="留空看全部"
                 @keydown.enter.prevent="search">
          <datalist id="history-names">
            <option v-for="n in names" :key="n" :value="n"></option>
          </datalist>
        </label>
        <label>
          <span>最近</span>
          <select v-model.number="days" @change="search">
            <option :value="7">7 天</option>
            <option :value="30">30 天</option>
            <option :value="60">60 天</option>
            <option :value="180">半年</option>
            <option :value="365">一年</option>
            <option :value="3650">全部</option>
          </select>
        </label>
        <button class="primary" :disabled="loading" @click="search">
          {{ loading ? '查询中…' : '查询' }}
        </button>
        <button @click="reset">重置</button>
      </div>

      <div class="modal-body history-body">
        <p v-if="loaded && !rows.length" class="history-empty">
          这段时间没有点单记录。
        </p>

        <div v-for="g in grouped" :key="g.day" class="history-day">
          <div class="history-dayhead">
            <b>{{ prettyDay(g.day) }}</b>
            <span>{{ g.items.length }} 条 · 合计 {{ totalOf(g.items).toFixed(0) }} 元</span>
          </div>
          <table class="history-table">
            <tbody>
              <tr v-for="(it, i) in g.items" :key="i">
                <td class="h-name">{{ it.name }}</td>
                <td class="h-dish">{{ it.content }}</td>
                <td class="h-price">{{ it.price ? Number(it.price).toFixed(0) : '' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </div>
  </div>
</template>
