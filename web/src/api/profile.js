import { request } from './request'

/** 获取当前登录用户个人资料（含角色与权限码） */
export function getProfile() {
  return request('/user/profile', { method: 'GET' })
}

/** 更新个人资料：avatarUrl / email / phone */
export function updateProfile(data) {
  return request('/user/profile', { method: 'PUT', data })
}

/** 修改个人密码：{ oldPassword, newPassword } */
export function changePassword(data) {
  return request('/user/profile/password', { method: 'POST', data })
}
