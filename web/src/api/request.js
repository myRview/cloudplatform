import { clearAllAuth, getToken } from '../utils/auth'

/**
 * 统一请求封装：基于浏览器原生 fetch，不引入额外 HTTP 库。
 *
 * 后端统一响应结构：{ code: 0, message: 'success', data: ... }
 * - code === 0 表示成功，直接返回 data；
 * - 业务异常（如密码错误，code=401）HTTP 状态可能仍为 200；
 * - 参数校验异常 HTTP 400、系统异常 HTTP 500，响应体同样是 Result 结构。
 */
export const baseURL = (import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/$/, '')
const DEFAULT_TIMEOUT = 15000

export async function request(path, options = {}) {
  const {
    method = 'GET',
    data,
    params,
    auth = true,
    timeout = DEFAULT_TIMEOUT,
  } = options

  const url = new URL(`${baseURL}${path}`, window.location.origin)
  if (params) {
    Object.entries(params).forEach(([key, value]) => {
      if (value !== undefined && value !== null && value !== '') {
        url.searchParams.append(key, String(value))
      }
    })
  }

  const headers = { Accept: 'application/json' }
  if (data !== undefined) {
    headers['Content-Type'] = 'application/json'
  }
  const token = getToken()
  if (auth && token) {
    // Sa-Token 从 Authorization 请求头读取 Token，不要加 Bearer 前缀
    headers.Authorization = token
  }

  const controller = new AbortController()
  const timer = window.setTimeout(() => controller.abort(), timeout)

  let response
  try {
    response = await fetch(url, {
      method,
      headers,
      body: data !== undefined ? JSON.stringify(data) : undefined,
      signal: controller.signal,
    })
  } catch (error) {
    if (error?.name === 'AbortError') {
      throw new Error('请求超时，请稍后重试')
    }
    throw new Error('网络异常，请确认后端服务已启动')
  } finally {
    window.clearTimeout(timer)
  }

  let result
  try {
    result = await response.json()
  } catch {
    throw new Error(`请求失败（HTTP ${response.status}）`)
  }

  const message = result?.message || `请求失败（HTTP ${response.status}）`

  // 登录接口的 401 是"账号或密码错误"，不应触发全局退出；auth:false 时只抛出错误交由页面展示
  if ((response.status === 401 || result?.code === 401) && auth) {
    clearAllAuth()
    window.dispatchEvent(new CustomEvent('auth:unauthorized', { detail: { message } }))
    const error = new Error(message)
    error.code = 401
    error.status = response.status
    throw error
  }

  if (!response.ok || result?.code !== 0) {
    // 保留业务码与 HTTP 状态，便于调用方按错误类型做精细处理（如聚焦对应输入框）
    const error = new Error(message)
    if (result?.code !== undefined) error.code = result.code
    error.status = response.status
    throw error
  }

  return result.data
}
