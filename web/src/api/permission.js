import { request } from './request'

/* ---------------- 权限维护 /permissions ---------------- */

/** 分页查询权限：{ current, size, keyword, type } -> { records, total, ... } */
export function fetchPermissions(params) {
  return request('/user/permissions', { method: 'GET', params })
}

/** 查询全部权限（不分页，供下拉与授权面板使用） */
export function fetchAllPermissions() {
  return request('/user/permissions/all', { method: 'GET' })
}

/** 按 ID 查询权限 */
export function fetchPermission(id) {
  return request(`/user/permissions/${id}`, { method: 'GET' })
}

/** 新增权限 */
export function createPermission(data) {
  return request('/user/permissions', { method: 'POST', data })
}

/** 更新权限（仅传需要变更的字段） */
export function updatePermission(id, data) {
  return request(`/user/permissions/${id}`, { method: 'PUT', data })
}

/** 删除权限（级联清理用户关联） */
export function deletePermission(id) {
  return request(`/user/permissions/${id}`, { method: 'DELETE' })
}

/* ---------------- 用户授权 /user-permissions ---------------- */

/** 全量分配用户权限：permissionIds 为空数组表示清空 */
export function assignPermissions(userId, permissionIds) {
  return request('/user/user-permissions/assign', {
    method: 'POST',
    data: { userId, permissionIds },
  })
}

/** 撤销用户的单个权限 */
export function revokePermission(userId, permissionId) {
  return request('/user/user-permissions/revoke', {
    method: 'POST',
    params: { userId, permissionId },
  })
}

/** 清空用户全部权限 */
export function clearUserPermissions(userId) {
  return request(`/user/user-permissions/${userId}`, { method: 'DELETE' })
}

/** 查询用户已拥有的权限（仅启用状态） */
export function fetchUserPermissions(userId) {
  return request(`/user/user-permissions/${userId}`, { method: 'GET' })
}

/** 判断当前登录用户是否拥有指定权限标识 */
export function checkPermission(code) {
  return request('/user/user-permissions/check', { method: 'GET', params: { code } })
}

/* ---------------- 角色维护 /roles ---------------- */

/** 分页查询角色：{ current, size, keyword } -> { records, total, ... } */
export function fetchRoles(params) {
  return request('/user/roles', { method: 'GET', params })
}

/** 查询全部角色（不分页，供下拉与穿梭框使用） */
export function fetchAllRoles() {
  return request('/user/roles/all', { method: 'GET' })
}

/** 按 ID 查询角色 */
export function fetchRole(id) {
  return request(`/user/roles/${id}`, { method: 'GET' })
}

/** 新增角色 */
export function createRole(data) {
  return request('/user/roles', { method: 'POST', data })
}

/** 更新角色（RoleUpdateRequest 仅含 name/description/status，不含 code） */
export function updateRole(id, data) {
  return request(`/user/roles/${id}`, { method: 'PUT', data })
}

/** 删除角色（系统内置角色不可删除） */
export function deleteRole(id) {
  return request(`/user/roles/${id}`, { method: 'DELETE' })
}

/** 查询角色已配置的权限（仅启用状态） */
export function fetchRolePermissions(roleId) {
  return request(`/user/roles/${roleId}/permissions`, { method: 'GET' })
}

/** 全量配置角色权限：permissionIds 为空数组表示清空 */
export function assignRolePermissions(roleId, permissionIds) {
  return request('/user/roles/permissions', {
    method: 'POST',
    data: { roleId, permissionIds },
  })
}

/* ---------------- 用户角色 /user-roles ---------------- */

/** 查询用户拥有的角色（仅启用状态） */
export function fetchUserRoles(userId) {
  return request(`/user/user-roles/${userId}`, { method: 'GET' })
}

/** 全量分配用户角色：roleIds 为空数组表示清空 */
export function assignUserRoles(userId, roleIds) {
  return request('/user/user-roles/assign', {
    method: 'POST',
    data: { userId, roleIds },
  })
}

/** 清空用户全部角色 */
export function clearUserRoles(userId) {
  return request(`/user/user-roles/${userId}`, { method: 'DELETE' })
}
