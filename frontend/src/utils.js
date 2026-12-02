/** 菜名拆分：顿号、逗号、分号、斜杠、换行、空格都算分隔 */
export function splitDishes(text) {
  const seen = {}
  return String(text || '')
    .split(/[、,，;；\/\n\r\t\s]+/)
    .map((s) => s.trim())
    .filter((s) => {
      if (!s || s.length > 60 || seen[s]) return false
      seen[s] = 1
      return true
    })
}

/** 把「红烧鲫鱼、土豆丝」拆成数组 */
export function splitPicked(content) {
  return String(content || '')
    .split(/[、,，;；\/\s]+/)
    .map((s) => s.trim())
    .filter(Boolean)
}

export function todayStr() {
  const d = new Date()
  const p = (n) => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate())
}
