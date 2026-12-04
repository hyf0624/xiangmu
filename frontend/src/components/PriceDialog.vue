<script setup>
import { ref, computed } from 'vue'
import { api } from '../api'

const props = defineProps({
  day: { type: String, required: true },
  people: { type: Array, default: () => [] }
})
const emit = defineEmits(['close', 'toast', 'applied'])

const fileInput = ref(null)
const file = ref(null)
const previewUrl = ref('')
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const prices = ref([])          // 跟 people 一一对应的价格（字符串，方便编辑）
const raw = ref('')

function pick() {
  if (fileInput.value) fileInput.value.click()
}

function accept(f) {
  if (!f) return
  if (!f.type.startsWith('image/')) { error.value = '只能选图片'; return }
  if (f.size > 8 * 1024 * 1024) { error.value = '图片超过 8MB'; return }
  error.value = ''
  prices.value = []
  raw.value = ''
  file.value = f
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
  previewUrl.value = URL.createObjectURL(f)
}

function onPick(e) {
  accept(e.target.files && e.target.files[0])
  e.target.value = ''
}

function onDrop(e) {
  accept(e.dataTransfer.files && e.dataTransfer.files[0])
}

async function run() {
  if (!file.value || loading.value) return
  loading.value = true
  error.value = ''
  try {
    const fd = new FormData()
    fd.append('file', file.value)
    const data = await api('POST', '/api/recognize/prices', fd)
    const got = (data && data.prices) || []
    raw.value = (data && data.raw) || ''
    if (!got.length) {
      error.value = '没认出金额，换张清楚点的试试'
      prices.value = []
      return
    }
    // 按行顺序套上去，多出来的丢掉
    prices.value = props.people.map((p, i) => (i < got.length ? String(got[i]) : ''))
    if (got.length !== props.people.length) {
      error.value = `认出 ${got.length} 个金额，列表有 ${props.people.length} 行，对不上的自己补一下`
    }
  } catch (e) {
    if (!e.unauthorized) error.value = e.message || '识别失败'
  } finally {
    loading.value = false
  }
}

const filled = computed(() => prices.value.filter((v) => String(v).trim() !== '').length)

async function apply() {
  if (saving.value) return
  const nums = prices.value.map((v) => {
    const n = parseFloat(v)
    return isNaN(n) || n < 0 ? 0 : n
  })
  if (!nums.length) return
  saving.value = true
  try {
    const r = await api('POST', '/api/price/apply?day=' + encodeURIComponent(props.day), { prices: nums })
    emit('toast', `已填 ${r.applied} 行价格`)
    emit('applied')
    emit('close')
  } catch (e) {
    if (!e.unauthorized) error.value = '保存失败：' + e.message
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="modal-mask" @click.self="$emit('close')">
    <div class="modal price-modal">
      <header class="modal-head">
        <span>识别价格</span>
        <button class="modal-x" aria-label="关闭" @click="$emit('close')">×</button>
      </header>

      <div class="modal-body">
        <div v-if="!file" class="drop" @click="pick" @dragover.prevent @drop.prevent="onDrop">
          <p class="drop-main">拖一张老板发的价格照片进来，或者点击选择</p>
          <p class="drop-hint">按列表顺序识别金额：第 1 个给第 1 行，第 2 个给第 2 行</p>
        </div>

        <div v-else>
          <div class="preview">
            <img :src="previewUrl" alt="价格图预览">
            <div class="preview-actions">
              <button @click="pick">换一张</button>
              <button class="primary" :disabled="loading" @click="run">
                {{ loading ? '识别中…' : '开始识别' }}
              </button>
            </div>
          </div>
        </div>

        <p v-if="error" class="modal-error">{{ error }}</p>

        <div v-if="prices.length" class="price-list">
          <div class="price-head">
            <span>识别结果 &nbsp;<b>{{ filled }}</b> / {{ people.length }} 行有价格</span>
            <span class="price-note">可以手动改</span>
          </div>
          <table class="price-table">
            <thead>
              <tr>
                <th class="p-no">#</th>
                <th>姓名</th>
                <th>点了什么</th>
                <th class="p-amount">价格</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(p, i) in people" :key="p.id">
                <td class="p-no">{{ i + 1 }}</td>
                <td class="p-name">{{ p.name }}</td>
                <td class="p-dish">{{ p.content || '（还没点）' }}</td>
                <td class="p-amount">
                  <input v-model="prices[i]" type="number" step="0.01" min="0"
                         inputmode="decimal" placeholder="0">
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <footer v-if="prices.length" class="modal-foot">
        <button @click="$emit('close')">取消</button>
        <button class="primary" :disabled="saving" @click="apply">
          {{ saving ? '保存中…' : `填到 ${filled} 行` }}
        </button>
      </footer>

      <input ref="fileInput" type="file" accept="image/*" hidden @change="onPick">
    </div>
  </div>
</template>
