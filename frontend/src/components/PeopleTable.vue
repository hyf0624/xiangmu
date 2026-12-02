<script setup>
defineProps({ people: { type: Array, default: () => [] } })
defineEmits(['field', 'confirm', 'remove', 'focus-row', 'blur-content'])
</script>

<template>
  <div class="rows-wrap">
    <table class="grid">
      <thead>
        <tr>
          <th class="c-no">#</th>
          <th>菜品</th>
          <th class="c-name">姓名</th>
          <th class="c-price">价格</th>
          <th class="c-ops">操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(p, i) in people" :key="p.id"
            class="prow"
            :class="{ confirmed: p.confirmed, others: !p.mine }"
            :data-id="p.id">

          <td class="num">{{ i + 1 }}</td>

          <td>
            <input class="porder" :value="p.content" :readonly="p.confirmed || !p.mine"
                   :placeholder="''" autocomplete="off"
                   @focus="$emit('focus-row', p.id)"
                   @blur="$emit('blur-content', p.id)"
                   @input="$emit('field', p.id, 'content', $event.target.value)">
          </td>

          <td>
            <input class="pname" :value="p.name" readonly
                   placeholder="姓名" autocomplete="off">
          </td>

          <td>
            <input class="pprice" type="number" step="0.01" min="0" inputmode="decimal"
                   :value="p.price ? p.price : ''" :readonly="p.confirmed || !p.mine"
                   :placeholder="p.mine ? '0' : ''"
                   @focus="$emit('focus-row', p.id)"
                   @input="$emit('field', p.id, 'price', $event.target.value)">
          </td>

          <td class="ops">
            <template v-if="p.mine">
              <button class="ck"
                      :aria-pressed="p.confirmed ? 'true' : 'false'"
                      :aria-label="p.confirmed ? '取消确认，重新编辑' : '确认这一条'"
                      @click="$emit('confirm', p.id)">
                <svg v-if="p.confirmed" viewBox="0 0 24 24" aria-hidden="true">
                  <path d="M17 3a2.828 2.828 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5L17 3z"
                        fill="none" stroke="currentColor" stroke-width="2"
                        stroke-linecap="round" stroke-linejoin="round"/>
                </svg>
                <svg v-else viewBox="0 0 24 24" aria-hidden="true">
                  <path d="M20 6L9 17l-5-5" fill="none" stroke="currentColor"
                        stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/>
                </svg>
              </button>
              <button class="del" aria-label="删除这一行" @click="$emit('remove', p.id)">×</button>
            </template>
            <span v-else class="locked">—</span>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>
