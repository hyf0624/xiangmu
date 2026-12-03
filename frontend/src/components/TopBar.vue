<script setup>
const props = defineProps({
  day: { type: String, required: true },
  maxDay: { type: String, default: '' },
  canRecognize: { type: Boolean, default: false },
  user: { type: Object, default: null },
  closed: { type: Boolean, default: false }
})
const emit = defineEmits(['change-day', 'copy', 'print', 'recognize', 'logout', 'users', 'password',
                          'history', 'add-person', 'close-day'])

function onChange(e) {
  const v = e.target.value
  // 浏览器日历里超出的日期是灰的，但手打能输进来，这里拦一道并把显示回滚
  if (props.maxDay && v && v > props.maxDay) {
    e.target.value = props.day
    emit('change-day', v)      // 交给 App 弹提示
    return
  }
  emit('change-day', v)
}
</script>

<template>
  <div class="top">
    <h1>香木菜馆</h1>
    <div class="toolbar">
      <input type="date" :value="day" :max="maxDay || null" @change="onChange">

      <button class="primary" :disabled="closed" @click="$emit('add-person')">
        <span aria-hidden="true">＋</span> 我要点餐
      </button>
      <button v-if="user && user.role === 'admin'" class="close-day"
              :disabled="closed" @click="$emit('close-day')">
        {{ closed ? '已截止' : '截止点餐' }}
      </button>

      <template v-if="user && user.role === 'admin'">
        <button v-if="canRecognize" class="primary-ghost" @click="$emit('recognize')">
          识别菜单
        </button>
        <button @click="$emit('copy')">复制清单</button>
        <button @click="$emit('print')">打印</button>
        <button @click="$emit('history')">历史</button>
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
