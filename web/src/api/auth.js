import { request } from './request'

/** 登录：username / phone / email 三选一 + password */
export function login(data) {
  return request('/user/login', { method: 'POST', data, auth: false })
}

/** 注册：username、email、phone、password 均必填（数据库列 NOT NULL） */
export function register(data) {
  return request('/user/register', { method: 'POST', data, auth: false })
}

/** 新增管理员账号（需登录调用）：创建后绑定 ADMIN 角色 */
export function createAdmin(data) {
  return request('/user/admin', { method: 'POST', data })
}

/** 退出登录：使服务端 Token 失效 */
export function logout() {
  return request('/user/logout', { method: 'POST' })
}

/** 获取当前登录用户，用于刷新页面后恢复登录态 */
export function getCurrentUser() {
  return request('/user/current')
}
