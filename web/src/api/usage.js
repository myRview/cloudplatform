import { request } from './request'

/** 查询当前用户的 token 消耗汇总（按模型分组） */
export function fetchTokenUsageStats() {
  return request('/agent/usage/stats', { method: 'GET' })
}
