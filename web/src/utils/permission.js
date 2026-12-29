/**
 * 前端细粒度权限工具。
 *
 * 权限码与后端 PermissionCode / c_permission.code 保持一致；
 * ADMIN 角色由后端 Sa-Token 返回通配符 "*"，对任意权限码均放行。
 */
export const SENSITIVE_AUDIT_PERMISSION = 'system:user:sensitive:view'

export function hasPermission(permissions, code) {
  const list = Array.isArray(permissions) ? permissions : []
  return list.includes('*') || list.includes(code)
}
