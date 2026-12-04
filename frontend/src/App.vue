<script setup>
import { ref, reactive, computed, onMounted, onUnmounted } from 'vue'
import { apiGet, apiPost, apiPut, apiDel, setToken, hasToken, setUnauthorizedHandler } from './api'
import { splitPicked, todayStr } from './utils'
import TopBar from './components/TopBar.vue'
import MenuPanel from './components/MenuPanel.vue'
import PeopleTable from './components/PeopleTable.vue'
import Toast from './components/Toast.vue'
import Login from './components/Login.vue'
import UploadDialog from './components/UploadDialog.vue'
import HistoryDialog from './components/HistoryDialog.vue'
import PriceDialog from './components/PriceDialog.vue'
import UserPanel from './components/UserPanel.vue'
import ChangePassword from './components/ChangePassword.vue'

const me = ref(null)
const checking = ref(true)

const day = ref(todayStr())
const board = reactive({ meat: [], veg: [], people: [], closed: false })
const boardDate = computed(() => new Intl.DateTimeFormat('zh-CN', {
  month: 'long', day: 'numeric', weekday: 'long'
}).format(new Date(day.value + 'T00:00:00')))
const confirmedCount = computed(() => board.people.filter((p) => p.confirmed).length)
const lastRowId = ref(null)
const toastRef = ref(null)
const canRecognize = ref(false)
const showUpload = ref(false)
const showUsers = ref(false)
const showHistory = ref(false)
const showPrice = ref(false)
const showPassword = ref(false)

const MAX_DISHES = 4                 // 一份最多点几道菜
const pending = {}
const timers = {}
let pollTimer = null

function toast(msg, err) {
  if (toastRef.value) toastRef.value.show(msg, err)
}

/* ---------- 登录 ---------- */

async function onLogin(user) {
  me.value = user
  await load()
  await ensureSeat()
  startPoll()
  checkRecognize()
}

async function logout() {
  try { await apiPost('/api/auth/logout') } catch (e) { /* 忽略 */ }
  setToken('')
  me.value = null
  stopPoll()
  board.meat = []
  board.veg = []
  board.people = []
}

/* ---------- 读写 ---------- */

async function load() {
  try {
    const b = await apiGet('/api/board?day=' + encodeURIComponent(day.value))
    board.meat = b.meat || []
    board.veg = b.veg || []
    board.people = b.people || []
    board.closed = !!b.closed
  } catch (e) {
    if (!e.unauthorized) toast('连不上服务：' + e.message, true)
  }
}

function queue(p, kind) {
  const key = kind + p.id
  pending[key] = true
  clearTimeout(timers[key])
  timers[key] = setTimeout(async () => {
    try {
      await apiPut('/api/order', {
        day: day.value,
        personId: p.id,
        content: p.content || '',
        confirmed: !!p.confirmed,
        price: Number(p.price) || 0
      })
    } catch (e) {
      if (!e.unauthorized) toast('保存失败：' + e.message, true)
    } finally {
      delete pending[key]
    }
  }, 600)
}

const hasPending = () => Object.keys(pending).length > 0

/* ---------- 菜单 ---------- */

/** 现在往哪一份里点菜：最后点过的、没确认的、自己的那一行 */
const activeTarget = computed(() => {
  if (lastRowId.value) {
    const focused = board.people.find((x) => x.id === lastRowId.value)
    if (focused && focused.mine && !focused.confirmed) return focused
  }
  return board.people.find((x) => x.mine && !x.confirmed) || null
})

async function addDishes(type, names) {
  let added = 0
  for (const name of names) {
    try {
      const r = await apiPost('/api/menu', { type, name, day: day.value })
      if (!board[type].some((d) => String(d.id) === String(r.id))) {
        board[type].push({ id: r.id, name: r.name })
        added++
      }
    } catch (e) {
      if (!e.unauthorized) toast('加「' + name + '」失败：' + e.message, true)
    }
  }
  if (added > 1) toast('加了 ' + added + ' 道菜')
}

async function removeDish(type, id, name) {
  if (!window.confirm('把「' + name + '」从菜单里删掉？')) return
  try {
    await apiDel('/api/menu/' + encodeURIComponent(id))
    board[type] = board[type].filter((d) => String(d.id) !== String(id))
  } catch (e) {
    if (!e.unauthorized) toast('删除失败：' + e.message, true)
  }
}

/** 菜单上的位置：荤菜在前、素菜在后，不在菜单里的算最后 */
function menuRank() {
  const order = {}
  board.meat.forEach((d, i) => { order[d.name] = i })
  board.veg.forEach((d, i) => { order[d.name] = board.meat.length + i })
  return (n) => (order[n] === undefined ? 9999 : order[n])
}

/** 手打完离开输入框时，把这一行的菜按菜单顺序理一遍 */
function sortMine(id) {
  const p = board.people.find((x) => x.id === id)
  if (!p || !p.mine || p.confirmed) return
  const rank = menuRank()
  const parts = splitPicked(p.content).slice().sort((a, b) => rank(a) - rank(b))
  const sorted = parts.join('、')
  if (sorted !== p.content) {
    p.content = sorted
    queue(p, 'o')
  }
}

/** 点菜名，加到自己"还开着"的那一行 */
function pickDish(name) {
  if (board.closed) {
    toast('今天的点餐已经截止了', true)
    return
  }
  // 优先加到最后点过的那一行（如果是自己的、还没确认）
  let target = null
  if (lastRowId.value) {
    const focused = board.people.find((x) => x.id === lastRowId.value)
    if (focused && focused.mine && !focused.confirmed) {
      target = focused
    }
  }
  // 否则找自己第一个还没确认的
  if (!target) {
    target = board.people.find((x) => x.mine && !x.confirmed)
  }
  if (!target) {
    const mineCount = board.people.filter((x) => x.mine).length
    if (mineCount === 0) {
      toast('列表里没有你的那一行，找管理员加账号', true)
    } else {
      toast('你的 ' + mineCount + ' 份都确认了。点铅笔改，或者再点「我要点餐」加一份', true)
    }
    return
  }
  const parts = splitPicked(target.content)
  if (parts.indexOf(name) >= 0) {
    toast('这一份已经点过「' + name + '」了，在右边点它后面的 × 可以去掉', true)
    return
  }
  if (parts.length >= MAX_DISHES) {
    toast('这一份最多 ' + MAX_DISHES + ' 道菜，要去掉一道再加', true)
    return
  }

  const rank = menuRank()
  const me = rank(name)
  let pos = parts.length
  for (let i = 0; i < parts.length; i++) {
    if (rank(parts[i]) > me) { pos = i; break }
  }
  parts.splice(pos, 0, name)

  target.content = parts.join('、')
  queue(target, 'o')
}

/* ---------- 人员 ---------- */

/** 右边某个标签上的 × ：从这一行去掉这道菜 */
function removeDishFromRow(id, name) {
  if (board.closed) { toast('今天的点餐已经截止了', true); return }
  const p = board.people.find((x) => x.id === id)
  if (!p || !p.mine || p.confirmed) return
  const parts = splitPicked(p.content).filter((n) => n !== name)
  p.content = parts.join('、')
  queue(p, 'o')
}

/** 右边那个「+ 加一道」输入框：可以打一个菜名，也可以粘贴一串 */
function addDishToRow(id, text) {
  if (board.closed) { toast('今天的点餐已经截止了', true); return }
  const p = board.people.find((x) => x.id === id)
  if (!p || !p.mine || p.confirmed) return
  const parts = splitPicked(p.content)
  if (parts.length >= MAX_DISHES) {
    toast('这一份最多 ' + MAX_DISHES + ' 道菜', true)
    return
  }
  const rank = menuRank()
  let skipped = 0
  splitPicked(text).forEach((name) => {
    if (parts.indexOf(name) >= 0) return
    if (parts.length >= MAX_DISHES) { skipped++; return }
    const me = rank(name)
    let pos = parts.length
    for (let i = 0; i < parts.length; i++) {
      if (rank(parts[i]) > me) { pos = i; break }
    }
    parts.splice(pos, 0, name)
  })
  if (skipped > 0) toast('最多 ' + MAX_DISHES + ' 道，有 ' + skipped + ' 道没加进去', true)
  p.content = parts.join('、')
  queue(p, 'o')
}

function onField(id, field, value) {
  if (board.closed) { toast('今天的点餐已经截止了', true); return }
  const p = board.people.find((x) => x.id === id)
  if (!p || !p.mine) return
  if (field === 'price') {
    const v = parseFloat(value)
    p.price = isNaN(v) || v < 0 ? 0 : v
  } else {
    p.content = value
  }
  queue(p, 'o')
}

function toggleConfirm(id) {
  if (board.closed) { toast('今天的点餐已经截止了', true); return }
  const p = board.people.find((x) => x.id === id)
  if (!p || !p.mine) return
  p.confirmed = !p.confirmed
  apiPut('/api/order', {
    day: day.value,
    personId: p.id,
    content: p.content || '',
    confirmed: !!p.confirmed,
    price: Number(p.price) || 0
  }).catch((e) => {
    p.confirmed = !p.confirmed
    if (!e.unauthorized) toast('操作失败：' + e.message, true)
  })
}

/* ---------- 座位（自己那行） ---------- */

/** 登录 / 切日期后调：当天没有自己的行就补一行 */
async function ensureSeat() {
  try {
    await apiPost('/api/person?day=' + encodeURIComponent(day.value) + '&once=1')
    await load()
  } catch (e) {
    if (!e.unauthorized) toast('占座失败：' + e.message, true)
  }
}

/** 管理员点一下截止，再点一下取消 */
async function toggleDay() {
  const wantClosed = !board.closed
  const ask = wantClosed
    ? '确定截止今天的点餐？截止后所有人都不能再改。'
    : '确定取消截止？大家又能继续点了。'
  if (!window.confirm(ask)) return
  try {
    await apiPost('/api/day/close?day=' + encodeURIComponent(day.value) + '&closed=' + wantClosed)
    board.closed = wantClosed
    toast(wantClosed ? '今天的点餐已截止' : '已取消截止，可以继续点')
  } catch (e) {
    if (!e.unauthorized) toast((wantClosed ? '截止' : '取消截止') + '失败：' + e.message, true)
  }
}

/** 点单明细右上角「我要点餐」：给自己加一行（点两份就用两次） */
async function addPerson() {
  try {
    const r = await apiPost('/api/person?day=' + encodeURIComponent(day.value) + '&once=0')
    lastRowId.value = r ? r.id : null      // 新加的这份直接当成本次点菜的目标
    await load()
  } catch (e) {
    if (!e.unauthorized) toast('添加失败：' + e.message, true)
  }
}

async function removePerson(id) {
  if (!window.confirm('删掉这一行？' + '\n' + '（里面的点单也会一起删掉）')) return
  try {
    await apiDel('/api/person/' + encodeURIComponent(id))
    board.people = board.people.filter((x) => x.id !== id)
  } catch (e) {
    if (!e.unauthorized) toast('删除失败：' + e.message, true)
  }
}

/* ---------- 图片识别 ---------- */

async function checkRecognize() {
  try {
    const r = await apiGet('/api/recognize/status')
    canRecognize.value = !!r.enabled
  } catch (e) {
    canRecognize.value = false
  }
}

async function onRecognized(payload) {
  const added = []
  for (const type of ['meat', 'veg']) {
    const names = payload[type] || []
    if (!names.length) continue
    await addDishes(type, names)
    added.push((type === 'meat' ? '荤菜 ' : '素菜 ') + names.length)
  }
  if (added.length) toast('已加入：' + added.join('，'))
}

/* ---------- 日期 / 复制 ---------- */

async function changeDay(v) {
  if (!v) return
  const today = todayStr()
  if (v > today) {
    toast('还没到的日子选不了，最多选到今天', true)
    return
  }
  day.value = v
  await load()
  ensureSeat()
}

function printOrders() {
  window.print()
}

function buildText() {
  const d = new Date(day.value + 'T00:00:00')
  const wk = '日一二三四五六'[d.getDay()]
  const L = []
  L.push(d.getMonth() + 1 + '月' + d.getDate() + '日 周' + wk + ' 点菜')
  if (board.meat.length) L.push('荤菜：' + board.meat.map((x) => x.name).join('、'))
  if (board.veg.length) L.push('素菜：' + board.veg.map((x) => x.name).join('、'))
  L.push('')
  board.people.forEach((p, i) => {
    L.push(i + 1 + '. ' + String(p.content || '').trim())
  })
  return L.join('\n')
}

async function doCopy() {
  const text = buildText()
  const done = () => toast('已复制')
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(text)
      done()
    } else {
      const ta = document.createElement('textarea')
      ta.value = text
      ta.style.position = 'fixed'
      ta.style.left = '-9999px'
      document.body.appendChild(ta)
      ta.select()
      document.execCommand('copy')
      document.body.removeChild(ta)
      done()
    }
  } catch (e) {
    toast('复制失败', true)
  }
}

/* ---------- 轮询 ---------- */

function startPoll() {
  stopPoll()
  pollTimer = setInterval(async () => {
    if (!me.value || hasPending()) return
    const ae = document.activeElement
    if (ae && ae.tagName === 'INPUT' && ae.closest('.prow')) return
    try {
      const b = await apiGet('/api/board?day=' + encodeURIComponent(day.value))
      board.meat = b.meat || []
      board.veg = b.veg || []
      board.people = b.people || []
    board.closed = !!b.closed
    } catch (e) { /* 抖动就下次再说 */ }
  }, 5000)
}

function stopPoll() {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

onMounted(async () => {
  setUnauthorizedHandler(() => {
    me.value = null
    stopPoll()
    toast('登录已过期，请重新登录', true)
  })

  if (!hasToken()) {
    checking.value = false
    return
  }
  try {
    me.value = await apiGet('/api/auth/me')
    await load()
    await ensureSeat()
    startPoll()
    checkRecognize()
  } catch (e) {
    me.value = null
  } finally {
    checking.value = false
  }
})

onUnmounted(() => {
  stopPoll()
  Object.keys(timers).forEach((k) => clearTimeout(timers[k]))
})
</script>

<template>
  <main v-if="me" class="wrap">
    <TopBar :day="day" :max-day="todayStr()" :can-recognize="canRecognize" :user="me"
            @change-day="changeDay" @copy="doCopy" @print="printOrders"
            @recognize="showUpload = true" @logout="logout"
            @users="showUsers = true" @password="showPassword = true"
            @history="showHistory = true" />

    <header class="board-banner">
      <div class="banner-copy">
        <time :datetime="day">{{ boardDate }}</time>
        <h2>点菜台</h2>
      </div>
    </header>

    <div class="board-layout">
      <MenuPanel :meat="board.meat" :veg="board.veg"
                 :can-edit="!!me && me.role === 'admin'"
                 @add="addDishes" @remove="removeDish" @pick="pickDish" />

      <section class="order-panel" aria-labelledby="orders-title">
        <header class="people-head">
          <h2 id="orders-title">点单明细</h2>
          <div class="head-acts">
            <span v-if="board.closed" class="closed-tag">已截止</span>
            <button class="primary" :disabled="board.closed" @click="addPerson">
              <span aria-hidden="true">＋</span> 我要点餐
            </button>
            <button v-if="me && me.role === 'admin'" class="price-btn"
                    :disabled="!board.people.length" @click="showPrice = true">
              识别价格
            </button>
            <button v-if="me && me.role === 'admin'" class="close-day"
                    :class="{ reopened: board.closed }" @click="toggleDay">
              {{ board.closed ? '取消截止' : '截止点餐' }}
            </button>
          </div>
        </header>

        <div v-if="board.people.length" class="order-progress">
          <progress :value="confirmedCount" :max="board.people.length" aria-label="点单确认进度" />
          <span>已确认 <strong>{{ confirmedCount }}</strong> / {{ board.people.length }} 份</span>
        </div>

        <PeopleTable v-if="board.people.length" :people="board.people"
                 :active-id="activeTarget ? activeTarget.id : ''"
                 :max-dishes="MAX_DISHES"
                     @field="onField" @confirm="toggleConfirm" @remove="removePerson"
                     @remove-dish="removeDishFromRow" @add-dish="addDishToRow"
                     @blur-content="sortMine" @focus-row="lastRowId = $event" />
        <div v-else class="empty">
          {{ board.closed ? '今天已经截止点餐了。' : '还没有人点餐，点右上角「我要点餐」开始。' }}
        </div>
      </section>
    </div>
  </main>

  <UploadDialog v-if="me && showUpload" @close="showUpload = false" @add="onRecognized" />
  <HistoryDialog v-if="me && showHistory" @close="showHistory = false" @toast="toast" />
  <PriceDialog v-if="me && showPrice" :day="day" :people="board.people"
               @close="showPrice = false" @toast="toast" @applied="load" />
  <UserPanel v-if="me && showUsers" @close="showUsers = false" @toast="toast" />
  <ChangePassword v-if="me && showPassword" @close="showPassword = false" @toast="toast" @done="logout" />

  <div v-if="checking && !me" class="boot" role="status">正在加载…</div>
  <Login v-else-if="!me" @success="onLogin" />

  <Toast ref="toastRef" />
</template>
