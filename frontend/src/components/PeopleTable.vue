<script setup>
defineProps({ people: { type: Array, default: () => [] } })
defineEmits(['field', 'confirm', 'remove', 'focus-row', 'blur-content'])
</script>

<template>
  <div class="rows-wrap">
    <table class="grid" role="table" aria-label="点单明细">
      <thead role="rowgroup">
        <tr role="row">
          <th scope="col" class="c-no">#</th>
          <th scope="col">菜品</th>
          <th scope="col" class="c-name">姓名</th>
          <th scope="col" class="c-price">价格</th>
          <th scope="col" class="c-ops">操作</th>
        </tr>
      </thead>
      <tbody role="rowgroup">
        <tr v-for="(p, i) in people" :key="p.id"
            class="prow" role="row"
            :class="{ confirmed: p.confirmed, others: !p.mine }"
            :data-id="p.id">

          <td class="num" role="cell">{{ i + 1 }}</td>

          <td class="entry-order" role="cell">
            <input class="porder" :value="p.content" :readonly="p.confirmed || !p.mine"
                   :placeholder="p.mine && !p.confirmed ? '选择菜单或输入菜名' : ''"
                   :aria-label="p.name + '的菜品'" autocomplete="off"
                   @focus="$emit('focus-row', p.id)"
                   @blur="$emit('blur-content', p.id)"
                   @input="$emit('field', p.id, 'content', $event.target.value)">
          </td>

          <td class="entry-name" role="cell">
            <span class="pname">{{ p.name }}</span>
          </td>

          <td class="entry-price" role="cell">
            <label class="price-input">
              <span v-if="p.price || p.mine" aria-hidden="true">¥</span>
              <input class="pprice" type="number" step="0.01" min="0" inputmode="decimal"
                   :value="p.price ? p.price : ''" :readonly="p.confirmed || !p.mine"
                   :placeholder="p.mine ? '0' : ''" :aria-label="p.name + '的价格'"
                   @focus="$emit('focus-row', p.id)"
                   @input="$emit('field', p.id, 'price', $event.target.value)">
            </label>
          </td>

          <td class="ops" role="cell">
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
