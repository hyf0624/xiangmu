<script setup>
import { ref } from 'vue'
import { splitDishes } from '../utils'

const props = defineProps({
  meat: { type: Array, default: () => [] },
  veg: { type: Array, default: () => [] },
  picked: { type: Array, default: () => [] },   // 当前这一份已经点了的菜
  canEdit: { type: Boolean, default: false }    // 只有管理员能增删菜单
})
const emit = defineEmits(['add', 'remove', 'pick'])

const input = ref({ meat: '', veg: '' })

function groupCount(type) {
  return (type === 'meat' ? props.meat : props.veg).length
}

function submit(type) {
  const parts = splitDishes(input.value[type])
  input.value[type] = ''
  if (parts.length) emit('add', type, parts)
}

function onPaste(e, type) {
  const text = (e.clipboardData || window.clipboardData).getData('text')
  if (!text) return
  const parts = splitDishes(text)
  if (parts.length < 2) return      // 只粘一个菜名就让浏览器默认处理
  e.preventDefault()
  input.value[type] = ''
  emit('add', type, parts)
}

const placeholder = (type) => (groupCount(type) ? '添加…' : '填一个菜名，回车')
const isPicked = (name) => props.picked.indexOf(name) >= 0
</script>

<template>
  <section class="menu-panel" aria-labelledby="menu-title">
    <header class="menu-head">
      <h2 id="menu-title">菜单</h2>
      <p>点菜名加入当前订单</p>
    </header>

    <div v-for="g in [{ type: 'meat', label: '荤菜', list: meat }, { type: 'veg', label: '素菜', list: veg }]"
         :key="g.type" class="dgroup">
      <header class="menu-group-head" :class="g.type">
        <h3>{{ g.label }}</h3>
        <span>{{ g.list.length }} 道</span>
      </header>
      <div class="chips">
        <span v-if="!g.list.length" class="nonelbl">
          {{ canEdit ? '输入或粘贴菜名添加' : '暂无菜品' }}
        </span>
        <span v-for="d in g.list" :key="d.id"
              class="chip" :class="[g.type, { picked: isPicked(d.name) }]">
          <button type="button" class="pick" :aria-pressed="isPicked(d.name)"
                  @click="$emit('pick', d.name, g.type)">
            <span v-if="isPicked(d.name)" class="tick" aria-hidden="true">✓</span>
            {{ d.name }}
          </button>
          <button v-if="canEdit" class="x" :aria-label="'删除 ' + d.name"
                  @click="$emit('remove', g.type, d.id, d.name)">×</button>
        </span>
        <input v-if="canEdit" v-model="input[g.type]" class="addin"
               :placeholder="placeholder(g.type)" :aria-label="'添加' + g.label"
               @keydown.enter.prevent="submit(g.type)"
               @paste="onPaste($event, g.type)">
      </div>
    </div>
  </section>
</template>
