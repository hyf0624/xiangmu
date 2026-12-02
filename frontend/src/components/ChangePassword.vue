<script setup>
import { ref } from 'vue'
import { apiPut, setToken } from '../api'

const emit = defineEmits(['close', 'toast', 'done'])

const oldPassword = ref('')
const newPassword = ref('')
const confirm = ref('')
const busy = ref(false)

async function submit() {
  if (newPassword.value.length < 6) {
    emit('toast', '新密码至少 6 位', true)
    return
  }
  if (newPassword.value !== confirm.value) {
    emit('toast', '两次输入的新密码不一样', true)
    return
  }
  busy.value = true
  try {
    await apiPut('/api/auth/password', {
      oldPassword: oldPassword.value,
      newPassword: newPassword.value
    })
    setToken('')            // 改完要重新登录
    emit('toast', '密码已改，请重新登录')
    emit('done')
    emit('close')
  } catch (e) {
    emit('toast', e.message, true)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="modal-mask" @click.self="$emit('close')">
    <div class="modal" style="width:min(400px,100%)">
      <header class="modal-head">
        <span>修改密码</span>
        <button class="modal-x" aria-label="关闭" @click="$emit('close')">×</button>
      </header>
      <div class="modal-body">
        <label class="login-field">
          <span>原密码</span>
          <input v-model="oldPassword" type="password" autocomplete="current-password">
        </label>
        <label class="login-field">
          <span>新密码</span>
          <input v-model="newPassword" type="password" autocomplete="new-password" placeholder="至少 6 位">
        </label>
        <label class="login-field">
          <span>再输一次</span>
          <input v-model="confirm" type="password" autocomplete="new-password">
        </label>
        <p class="login-tip" style="margin:10px 0 0">改完所有设备都要重新登录</p>
      </div>
      <footer class="modal-foot">
        <button @click="$emit('close')">取消</button>
        <button class="primary" :disabled="busy" @click="submit">{{ busy ? '提交中…' : '确定' }}</button>
      </footer>
    </div>
  </div>
</template>
