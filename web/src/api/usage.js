import { request } from './request'

/**
 * 查询当前登录用户今日（自然日）的 token 消耗汇总，按模型分组。
 */
export function fetchMyTodayUsage() {
  return request('/agent/usage/user/count', { method: 'GET' })
}

/**
 * 查询当前登录用户近 N 天（含今天）每天的总 token 消耗，按日期升序。
 * @param {number} days 统计天数，1-30，默认 7
 */
export function fetchMyDailyUsage(days = 7) {
  return request('/agent/usage/user/daily', { method: 'GET', params: { days } })
}

/**
 * 查询全平台模型消耗明细。
 * 不传 model 时，后端 selectListByModel 返回所有模型的明细，无需前端维护模型清单。
 */
export function fetchModelUsage(model) {
  return request('/agent/usage/model', { method: 'GET', params: { model } })
}

/** 把 Date / ISO 字符串等输入统一规范为后端要求的 yyyy-MM，非法值返回 undefined（后端默认当月） */
export function normalizeMonth(month) {
  if (month instanceof Date && !Number.isNaN(month.getTime())) {
    return `${month.getFullYear()}-${String(month.getMonth() + 1).padStart(2, '0')}`
  }
  if (typeof month !== 'string') return undefined
  const match = month.trim().match(/^(\d{4})-(0[1-9]|1[0-2])/)
  return match ? `${match[1]}-${match[2]}` : undefined
}

/**
 * 查询指定月份每天的 token 消耗量（全平台，管理员权限）。
 * @param {string|Date} month 月份，格式 yyyy-MM，不传默认当月
 * @param {string} [model] 可选模型名称
 * @returns {Promise<{month: string, totalTokens: number, inputTokens: number, outputTokens: number, requests: number, days: Array}>}
 */
export function fetchDailyTokenUsage(month, model) {
  return request('/agent/usage/daily', {
    method: 'GET',
    params: { month: normalizeMonth(month), model },
  })
}

/** 拉取全平台（或指定模型）明细，按模型聚合成仪表盘统计结构 */
export async function fetchTokenUsageStats(model) {
  const rows = await fetchModelUsage(model)
  const list = Array.isArray(rows) ? rows : []
  const grouped = new Map()
  const stats = {
    totalRequests: 0,
    usageReportedCount: 0,
    totalInputTokens: 0,
    totalOutputTokens: 0,
    totalTokens: 0,
    byModel: [],
  }

  list.forEach((row) => {
    const modelName = row?.modelName || '未知模型'
    const input = Number(row?.inputTokens || 0)
    const output = Number(row?.outputTokens || 0)
    const total = row?.totalTokens == null ? input + output : Number(row.totalTokens)
    if (row?.totalTokens != null) stats.usageReportedCount += 1

    let item = grouped.get(modelName)
    if (!item) {
      item = { modelName, requests: 0, inputTokens: 0, outputTokens: 0, totalTokens: 0 }
      grouped.set(modelName, item)
      stats.byModel.push(item)
    }
    item.requests += 1
    item.inputTokens += input
    item.outputTokens += output
    item.totalTokens += total

    stats.totalRequests += 1
    stats.totalInputTokens += input
    stats.totalOutputTokens += output
    stats.totalTokens += total
  })

  stats.byModel.sort((a, b) => b.totalTokens - a.totalTokens)
  return stats
}
