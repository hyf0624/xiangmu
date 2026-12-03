const KEY = 'diancai.auth'

let token = ''
try { token = localStorage.getItem(KEY) || '' } catch (e) { token = '' }

let unauthHandler = null
/** App 挂载时注册：token 失效时切回登录页 */
export function setUnauthorizedHandler(fn) { unauthHandler = fn }

export function getToken() { return token }
export function hasToken() { return !!token }

export function setToken(t) {
  token = t || ''
  try {
    if (token) localStorage.setItem(KEY, token)
    else localStorage.removeItem(KEY)
  } catch (e) { /* localStorage 不可用就算了，本次会话内仍可用 */ }
}

/** 统一的接口封装：自动带 token，401 抛特定错误 */
export async function api(method, path, body) {
  const opt = { method, headers: {} }
  if (token) opt.headers['Authorization'] = 'Bearer ' + token
  if (body instanceof FormData) {
    // 上传：Content-Type 交给浏览器自己写（要带 boundary），我们只管带 token
    opt.body = body
  } else if (body !== undefined) {
    opt.headers['Content-Type'] = 'application/json'
    opt.body = JSON.stringify(body)
  }

  const res = await fetch(path, opt)
  const text = await res.text()
  let data = null
  if (text) {
    try { data = JSON.parse(text) } catch (e) { data = null }
  }

  if (res.status === 401) {
    setToken('')
    const err = new Error((data && data.error) || '登录已过期')
    err.unauthorized = true
    if (unauthHandler) unauthHandler()
    throw err
  }
  if (!res.ok) {
    throw new Error((data && data.error) || ('HTTP ' + res.status))
  }
  return data
}

export const apiGet = (path) => api('GET', path)
export const apiPost = (path, body) => api('POST', path, body)
export const apiPut = (path, body) => api('PUT', path, body)
export const apiDel = (path) => api('DELETE', path)
