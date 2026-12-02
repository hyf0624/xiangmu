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
  <main class="login-page">
    <div class="login-layout">
      <div class="login-visual">
        <div class="brand">
          <span class="brand-mark" aria-hidden="true">香</span>
          <span class="brand-name">香木菜馆</span>
        </div>
      </div>

      <form class="login-form" aria-labelledby="login-title" @submit.prevent="submit">
        <h1 id="login-title">登录点菜</h1>

        <label class="login-field">
          <span>用户名</span>
          <input v-model="username" autocomplete="username" placeholder="输入你的姓名">
        </label>

        <label class="login-field">
          <span>密码</span>
          <input v-model="password" type="password" autocomplete="current-password" placeholder="输入密码">
        </label>

        <p v-if="error" class="login-error" role="alert">{{ error }}</p>

        <button type="submit" class="primary login-btn" :disabled="loading">
          {{ loading ? '登录中…' : '登录' }}
        </button>

        <p class="login-tip">忘记密码？联系何逸飞重置</p>
      </form>
    </div>
  </main>
</template>
