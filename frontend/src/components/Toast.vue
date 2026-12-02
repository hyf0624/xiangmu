<script setup>
import { ref } from 'vue'

const visible = ref(false)
const text = ref('')
const isError = ref(false)
let timer = null

defineExpose({
  show(msg, err) {
    text.value = msg
    isError.value = !!err
    visible.value = true
    clearTimeout(timer)
    timer = setTimeout(() => { visible.value = false }, err ? 5000 : 1800)
  }
})
</script>

<template>
  <div v-if="visible" class="toast" :class="{ err: isError }">{{ text }}</div>
</template>
