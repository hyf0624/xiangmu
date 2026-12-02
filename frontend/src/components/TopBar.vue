<script setup>
defineProps({
  day: { type: String, required: true },
  canRecognize: { type: Boolean, default: false },
  user: { type: Object, default: null }
})
defineEmits(['change-day', 'copy', 'print', 'recognize', 'logout', 'users', 'password'])
</script>

<template>
  <div class="top">
    <h1>香木菜馆</h1>
    <div class="toolbar">
      <input type="date" :value="day" @change="$emit('change-day', $event.target.value)">
      <template v-if="user && user.role === 'admin'">
        <button v-if="canRecognize" class="primary-ghost" @click="$emit('recognize')">
          识别菜单
        </button>
        <button @click="$emit('copy')">复制清单</button>
        <button @click="$emit('print')">打印</button>
      </template>

      <span v-if="user" class="who">
        <b>{{ user.username }}</b>
        <button v-if="user.role === 'admin'" class="link-btn" @click="$emit('users')">用户</button>
        <button class="link-btn" @click="$emit('password')">改密码</button>
        <button class="link-btn" @click="$emit('logout')">退出</button>
      </span>
    </div>
  </div>
</template>
