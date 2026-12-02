<script setup>
defineProps({
  day: { type: String, required: true },
  canRecognize: { type: Boolean, default: false },
  user: { type: Object, default: null }
})
defineEmits(['change-day', 'copy', 'print', 'recognize', 'logout', 'users', 'password'])
</script>

<template>
  <header class="top">
    <div class="brand">
      <span class="brand-mark" aria-hidden="true">香</span>
      <h1>香木菜馆</h1>
    </div>
    <div class="toolbar">
      <input type="date" aria-label="点菜日期" :value="day" @change="$emit('change-day', $event.target.value)">
      <template v-if="user && user.role === 'admin'">
        <button v-if="canRecognize" class="primary-ghost" @click="$emit('recognize')">
          识别菜单
        </button>
        <button @click="$emit('copy')">复制清单</button>
        <button @click="$emit('print')">打印</button>
      </template>

      <div v-if="user" class="who">
        <span class="user-avatar" aria-hidden="true">{{ user.username.slice(0, 1) }}</span>
        <b>{{ user.username }}</b>
        <div class="account-actions">
          <button v-if="user.role === 'admin'" class="link-btn" @click="$emit('users')">用户</button>
          <button class="link-btn" @click="$emit('password')">改密码</button>
          <button class="link-btn" @click="$emit('logout')">退出</button>
        </div>
      </div>
    </div>
  </header>
</template>
