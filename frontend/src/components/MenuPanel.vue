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
  <section class="card">
    <h2>菜单</h2>

    <div v-for="g in [{ type: 'meat', label: '荤菜', list: meat }, { type: 'veg', label: '素菜', list: veg }]"
         :key="g.type" class="dgroup">
      <div class="lbl" :class="g.type">{{ g.label }}</div>
      <div class="chips">
        <span v-if="!g.list.length" class="nonelbl">
          还没加菜，可以粘贴一串菜名，也可以打字回车
        </span>
        <span v-for="d in g.list" :key="d.id"
              class="chip" :class="[g.type, { picked: isPicked(d.name) }]" :data-name="d.name"
              :title="isPicked(d.name) ? '再点一下取消这道' : '点一下加到正在填的那一份'"
              @click="$emit('pick', d.name, g.type)">
          <span v-if="isPicked(d.name)" class="tick" aria-hidden="true">✓</span>
          <span class="txt">{{ d.name }}</span>
          <button v-if="canEdit" class="x" :aria-label="'删除 ' + d.name"
                  @click.stop="$emit('remove', g.type, d.id, d.name)">×</button>
        </span>
        <input v-if="canEdit" v-model="input[g.type]" class="addin"
               :placeholder="placeholder(g.type)"
               @keydown.enter.prevent="submit(g.type)"
               @paste="onPaste($event, g.type)">
      </div>
    </div>
  </section>
</template>
