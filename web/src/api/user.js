import { request } from './request'

/** 分页查询用户：{ current, size, username, status, roleId, roleCode, email, phone, createTimeStart, createTimeEnd } */
export function fetchUsers(params) {
  return request('/user/users/page', { method: 'GET', params })
}

/** 查询用户总数：返回 number */
export function fetchUserCount() {
  return request('/user/users/count', { method: 'GET' })
}

/** 按 ID 查询用户（邮箱/手机号默认脱敏） */
export function fetchUser(id) {
  return request(`/user/users/${id}`, { method: 'GET' })
}

/** 查看用户敏感信息明文（需权限，每次调用自动留痕） */
export function fetchUserPlain(id) {
  return request(`/user/sensitive/users/${id}/plain`, { method: 'GET' })
}

/** 分页查询敏感信息明文访问留痕：{ current, size, targetUserId, operatorId } */
export function fetchSensitiveAccessLogs(params) {
  return request('/user/sensitive/pages', { method: 'GET', params })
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
