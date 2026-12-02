<script setup>
import { ref } from 'vue'
import { apiPost, setToken } from '../api'

const emit = defineEmits(['success'])
const username = ref('')
const password = ref('')
const loading = ref(false)
const error = ref('')

async function submit() {
  const u = username.value.trim()
  if (!u || !password.value) {
    error.value = '用户名和密码都要填'
    return
  }
  loading.value = true
  error.value = ''
  try {
    const r = await apiPost('/api/auth/login', { username: u, password: password.value })
    setToken(r.token)
    emit('success', r.user)
  } catch (e) {
    error.value = e.message || '登录失败'
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <!-- 登录前挡住整页，没有关闭按钮 -->
  <div class="modal-mask login-mask">
    <form class="modal login-modal" @submit.prevent="submit">
      <h1>香木菜馆</h1>
      <p class="login-sub">点菜之前先登录</p>

      <label class="login-field">
        <span>用户名</span>
        <input v-model="username" autocomplete="username" placeholder="你的名字">
      </label>

      <label class="login-field">
        <span>密码</span>
        <input v-model="password" type="password" autocomplete="current-password" placeholder="密码">
      </label>

      <p v-if="error" class="login-error">{{ error }}</p>

      <button type="submit" class="primary login-btn" :disabled="loading">
        {{ loading ? '登录中…' : '登录' }}
      </button>

      <p class="login-tip">忘记密码找何逸飞重置</p>
    </form>
  </div>
</template>
