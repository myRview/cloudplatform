/**
 * 登录态本地存储工具。
 *
 * 勾选"记住我"时存 localStorage（长期有效），否则存 sessionStorage（关闭标签页失效）。
 * 后端由 Sa-Token 签发 JWT Token（会话存于 Redis），请求头原样传递 Authorization，不加 Bearer 前缀。
 */
const TOKEN_KEY = 'cloudplatform_token'
const USER_KEY = 'cloudplatform_user'

export function getToken() {
  return localStorage.getItem(TOKEN_KEY) || sessionStorage.getItem(TOKEN_KEY) || ''
}

export function setToken(token, remember = true) {
  clearToken()
  if (remember) {
    localStorage.setItem(TOKEN_KEY, token)
  } else {
    sessionStorage.setItem(TOKEN_KEY, token)
  }
}

export function clearToken() {
  localStorage.removeItem(TOKEN_KEY)
  sessionStorage.removeItem(TOKEN_KEY)
}

export function getCachedUser() {
  try {
    const raw = localStorage.getItem(USER_KEY) || sessionStorage.getItem(USER_KEY)
    return raw ? JSON.parse(raw) : null
  } catch {
    return null
  }
}

export function setCachedUser(user) {
  const raw = JSON.stringify(user || {})
  localStorage.setItem(USER_KEY, raw)
  sessionStorage.setItem(USER_KEY, raw)
}

export function clearAllAuth() {
  clearToken()
  localStorage.removeItem(USER_KEY)
  sessionStorage.removeItem(USER_KEY)
}
