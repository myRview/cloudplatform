import { request } from './request'

/** 分页查询用户：{ current, size, username } -> { records, total, current, size } */
export function fetchUsers(params) {
  return request('/user/users/page', { method: 'GET', params })
}

/** 按 ID 查询用户 */
export function fetchUser(id) {
  return request(`/user/users/${id}`, { method: 'GET' })
}

/** 新增用户：username/password/email/phone 必填，avatarUrl 可选 */
export function createUser(data) {
  return request('/user/users', { method: 'POST', data })
}

/** 更新用户：仅传需要变更的字段（不支持改用户名与密码） */
export function updateUser(id, data) {
  return request(`/user/users/${id}`, { method: 'PUT', data })
}

/** 删除用户 */
export function deleteUser(id) {
  return request(`/user/users/${id}`, { method: 'DELETE' })
}

/** 修改密码：{ id, password } */
export function updatePassword(data) {
  return request('/user/users/updatePassword', { method: 'POST', data })
}
