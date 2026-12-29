import { baseURL, request } from './request'
import { clearAllAuth, getToken } from '../utils/auth'

/**
 * SSE 事件解析器。
 *
 * 后端 /agent/chat 返回 Flux<ServerSentEvent<String>>：
 *   data:第一段\n\n
 *   data:第二段\n\n
 * 一次 fetch read 可能只收到半条事件，也可能一次收到多条事件，
 * 因此按空行切分缓冲，并把同一事件内的多个 data 行用换行合并。
 */
export function createSseDecoder(onData, onUsage) {
  let buffer = ''

  function extractEvent(raw) {
    let eventName = ''
    const dataLines = []
    for (const line of raw.split('\n')) {
      if (!line || line.startsWith(':')) continue // 空行、心跳注释
      if (line.startsWith('event:')) {
        eventName = line.slice(6).trim()
      } else if (line.startsWith('data:')) {
        let value = line.slice(5)
        if (value.startsWith(' ')) value = value.slice(1)
        dataLines.push(value)
      }
    }
    if (!dataLines.length) return null
    const payload = dataLines.join('\n')
    return payload === '[DONE]' ? null : { event: eventName, payload }
  }

  function dispatch(raw) {
    const parsed = extractEvent(raw)
    if (!parsed) return
    if (parsed.event === 'token_usage') {
      try {
        onUsage?.(JSON.parse(parsed.payload))
      } catch {
        // 用量事件解析失败时忽略，不影响正文展示
      }
    } else {
      onData?.(parsed.payload)
    }
  }

  return {
    push(chunk) {
      // 统一换行符，跨 read 的 \r\n 也能正确合并
      buffer = (buffer + chunk).replace(/\r\n/g, '\n')
      let index = buffer.indexOf('\n\n')
      while (index !== -1) {
        const raw = buffer.slice(0, index)
        buffer = buffer.slice(index + 2)
        dispatch(raw)
        index = buffer.indexOf('\n\n')
      }
    },
    flush() {
      if (buffer.trim()) dispatch(buffer)
      buffer = ''
    },
  }
}

/**
 * 通用 SSE 流式 POST：后端返回 Flux<ServerSentEvent<String>>。
 * 鉴权失败或参数错误发生在建立流之前，返回的是 JSON Result 而非 SSE。
 */
async function postAgentStream(path, payload, { onChunk, onUsage, signal } = {}) {
  const url = new URL(`${baseURL}${path}`, window.location.origin)
  const headers = {
    // 同时允许 JSON：业务异常经全局处理器返回 Result，若只声明 SSE 会触发 406/500
    Accept: 'text/event-stream, application/json',
    'Content-Type': 'application/json',
    'Cache-Control': 'no-cache',
  }
  const token = getToken()
  if (token) {
    // 后端拦截器直接读取 Authorization 作为 Redis key，不加 Bearer 前缀
    headers.Authorization = token
  }

  let response
  try {
    response = await fetch(url, {
      method: 'POST',
      headers,
      body: JSON.stringify(payload),
      signal,
    })
  } catch (error) {
    if (error?.name === 'AbortError') throw error
    throw new Error('网络异常，请确认 AI 服务已启动')
  }

  // 参数校验/鉴权失败发生在建立流之前：BusinessException 经全局处理器返回 HTTP 200 + JSON Result
  const contentType = response.headers.get('Content-Type') || ''
  if (contentType.includes('application/json')) {
    let detail = `请求失败（HTTP ${response.status}）`
    try {
      const result = await response.json()
      detail = result?.message || detail
      if (response.status === 401 || result?.code === 401) {
        clearAllAuth()
        window.dispatchEvent(
          new CustomEvent('auth:unauthorized', { detail: { message: detail } }),
        )
      }
    } catch {
      // 非 Result 结构时保留默认提示
    }
    throw new Error(detail)
  }

  if (!response.ok || !response.body) {
    throw new Error(`请求失败（HTTP ${response.status}）`)
  }

  const reader = response.body.getReader()
  const textDecoder = new TextDecoder('utf-8')
  const decoder = createSseDecoder((chunk) => onChunk?.(chunk), (usage) => onUsage?.(usage))

  try {
    for (;;) {
      const { done, value } = await reader.read()
      if (done) break
      decoder.push(textDecoder.decode(value, { stream: true }))
    }
    decoder.push(textDecoder.decode())
    decoder.flush()
  } catch (error) {
    if (error?.name === 'AbortError') throw error
    throw new Error('读取流式响应失败，请重试')
  } finally {
    try {
      reader.releaseLock()
    } catch {
      // 流已关闭时忽略
    }
  }
}

/* ---------------- 会话管理：/agent/session ---------------- */

export function fetchAgentSessions() {
  return request('/agent/session/list')
}

export function renameAgentSession({ sessionId, title }) {
  return request('/agent/session/rename', {
    method: 'POST',
    data: { sessionId, title },
  })
}

export function deleteAgentSession(sessionId) {
  return request('/agent/session/delete', {
    method: 'DELETE',
    params: { sessionId },
  })
}

/* ---------------- 对话记忆：/agent ---------------- */

export function fetchAgentHistory(sessionId) {
  return request('/agent/history', { params: { sessionId } })
}

export function clearAgentMemory(sessionId) {
  return request('/agent/memory', { method: 'DELETE', params: { sessionId } })
}

export function fetchAgentUsageStats() {
  return request('/agent/usage/stats')
}

export function fetchAgentUsageList(sessionId) {
  return request('/agent/usage/list', { params: { sessionId } })
}

/**
 * 智能助手聊天接口（SSE 流式输出，支持指定模型）：POST /agent/chat。
 * model 必填（与后端 ModelEnum 一致）；temperature 为 null 时后端使用默认温度。
 * onChunk 逐块回调文本，onUsage 回调末尾 token 用量事件；流读取完成后 resolve，取消或异常时 reject。
 *
 * @param {{sessionId?: string, message: string, model: string, temperature?: number|null}} payload
 * @param {{onChunk?: (text: string) => void, signal?: AbortSignal}} options
 */
export function streamAgentChat({ sessionId, message, model, temperature }, options = {}) {
  return postAgentStream(
    '/agent/chat',
    {
      ...(sessionId ? { sessionId } : {}),
      message,
      ...(model ? { model } : {}),
      ...(temperature !== undefined && temperature !== null ? { temperature } : {}),
    },
    options,
  )
}
