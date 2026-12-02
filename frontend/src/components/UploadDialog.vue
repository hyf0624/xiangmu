<script setup>
import { ref, computed, reactive } from 'vue'

const emit = defineEmits(['close', 'add'])

const fileInput = ref(null)
const file = ref(null)
const previewUrl = ref('')
const loading = ref(false)
const error = ref('')
const result = ref(null)
const usage = ref(null)
const picked = reactive({ meat: [], veg: [] })

const groups = [
  { type: 'meat', label: '荤菜' },
  { type: 'veg', label: '素菜' }
]

const total = computed(() => picked.meat.length + picked.veg.length)

function pick() {
  if (fileInput.value) fileInput.value.click()
}

function accept(f) {
  if (!f) return
  if (!f.type.startsWith('image/')) {
    error.value = '只能选图片'
    return
  }
  if (f.size > 8 * 1024 * 1024) {
    error.value = '图片超过 8MB'
    return
  }
  error.value = ''
  result.value = null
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
    const res = await fetch('/api/recognize', { method: 'POST', body: fd })
    const text = await res.text()
    let data = null
    try { data = text ? JSON.parse(text) : null } catch (e) { data = null }
    if (!res.ok) throw new Error((data && data.error) || ('HTTP ' + res.status))

    result.value = { meat: data.meat || [], veg: data.veg || [] }
    usage.value = data.usage || null
    picked.meat = result.value.meat.slice()
    picked.veg = result.value.veg.slice()
    if (!result.value.meat.length && !result.value.veg.length) {
      error.value = '没认出菜名，换张清楚点的试试'
    }
  } catch (e) {
    error.value = e.message || '识别失败'
  } finally {
    loading.value = false
  }
}

function confirm() {
  emit('add', { meat: picked.meat.slice(), veg: picked.veg.slice() })
  emit('close')
}
</script>

<template>
  <div class="modal-mask" @click.self="$emit('close')">
    <div class="modal">
      <header class="modal-head">
        <span>识别菜单</span>
        <button class="modal-x" aria-label="关闭" @click="$emit('close')">×</button>
      </header>

      <div class="modal-body">
        <div v-if="!file" class="drop" @click="pick" @dragover.prevent @drop.prevent="onDrop">
          <p class="drop-main">拖一张菜单图片到这里，或者点击选择</p>
          <p class="drop-hint">jpg / png，8MB 以内。手机拍的、截图都行</p>
        </div>

        <div v-else class="preview">
          <img :src="previewUrl" alt="菜单预览">
          <div class="preview-actions">
            <button @click="pick">换一张</button>
            <button class="primary" :disabled="loading" @click="run">
              {{ loading ? '识别中…' : '开始识别' }}
            </button>
          </div>
        </div>

        <p v-if="error" class="modal-error">{{ error }}</p>

        <div v-if="result" class="result">
          <div v-for="g in groups" :key="g.type" class="rgroup">
            <div class="rtitle" :class="g.type">
              {{ g.label }} · {{ result[g.type].length }} 道
            </div>
            <div class="ritems">
              <label v-for="n in result[g.type]" :key="n" class="ritem">
                <input type="checkbox" v-model="picked[g.type]" :value="n">
                <span>{{ n }}</span>
              </label>
              <span v-if="!result[g.type].length" class="rempty">没识别到</span>
            </div>
          </div>
        </div>
      </div>

      <footer v-if="result" class="modal-foot">
        <span v-if="usage" class="usage-tip">
          {{ usage.total }} tokens · 约 {{ usage.cost }} 元
        </span>
        <button @click="$emit('close')">取消</button>
        <button class="primary" :disabled="!total" @click="confirm">
          加入菜单（{{ total }} 道）
        </button>
      </footer>

      <input ref="fileInput" type="file" accept="image/*" hidden @change="onPick">
    </div>
  </div>
</template>
