<script setup>
import { ref, onMounted } from 'vue'
import { apiGet, apiPost, apiDel, apiPut } from '../api'

const emit = defineEmits(['close', 'toast'])

const users = ref([])
const loading = ref(true)
const newName = ref('')
const busy = ref(false)

async function load() {
  loading.value = true
  try {
    users.value = await apiGet('/api/users')
  } catch (e) {
    emit('toast', e.message, true)
  } finally {
    loading.value = false
  }
}

async function add() {
  const name = newName.value.trim()
  if (!name || busy.value) return
  busy.value = true
  try {
    const r = await apiPost('/api/users', { username: name })
    newName.value = ''
    await load()
    emit('toast', '已添加「' + name + '」，密码 ' + r.password)
  } catch (e) {
    emit('toast', e.message, true)
  } finally {
    busy.value = false
  }
}

async function remove(u) {
  if (!window.confirm('删掉用户「' + u.username + '」？他之后就不能登录了')) return
  try {
    await apiDel('/api/users/' + encodeURIComponent(u.id))
    await load()
    emit('toast', '已删除「' + u.username + '」')
  } catch (e) {
    emit('toast', e.message, true)
  }
}

async function reset(u) {
  if (!window.confirm('把「' + u.username + '」的密码重置成默认密码？')) return
  try {
    const r = await apiPut('/api/users/' + encodeURIComponent(u.id) + '/password', {})
    emit('toast', '密码已重置为 ' + r.password)
  } catch (e) {
    emit('toast', e.message, true)
  }
}

onMounted(load)
</script>

<template>
  <div class="modal-mask" @click.self="$emit('close')">
    <div class="modal" style="width:min(520px,100%)">
      <header class="modal-head">
        <span>用户管理</span>
        <button class="modal-x" aria-label="关闭" @click="$emit('close')">×</button>
      </header>

      <div class="modal-body">
        <div class="add-user">
          <input v-model="newName" placeholder="输入名字，回车添加"
                 @keydown.enter.prevent="add">
          <button class="primary" :disabled="busy || !newName.trim()" @click="add">添加</button>
        </div>
        <p class="add-hint">新用户默认密码 123456，登录后可以自己改</p>

        <div v-if="loading" class="user-empty">加载中…</div>
        <div v-else class="user-list">
          <div v-for="u in users" :key="u.id" class="user-row">
            <span class="user-name">{{ u.username }}</span>
            <span v-if="u.role === 'admin'" class="user-badge">管理员</span>
            <span class="user-ops">
              <button class="link-btn" @click="reset(u)">重置密码</button>
              <button v-if="u.role !== 'admin'" class="link-btn danger" @click="remove(u)">删除</button>
            </span>
          </div>
        </div>
      </div>

      <footer class="modal-foot">
        <span class="user-count">共 {{ users.length }} 人</span>
        <button @click="$emit('close')">关闭</button>
      </footer>
    </div>
  </div>
</template>
