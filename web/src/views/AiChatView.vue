<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowDown,
  ArrowUp,
  DataAnalysis,
  Delete,
  DocumentCopy,
  Download,
  EditPen,
  Expand,
  Fold,
  HomeFilled,
  MoreFilled,
  Plus,
  Search,
  Setting,
  Share,
  User,
  VideoPause,
} from '@element-plus/icons-vue'
import {
  clearAgentMemory,
  deleteAgentSession,
  fetchAgentHistory,
  fetchAgentSessions,
  fetchAgentUsageList,
  fetchAgentUsageStats,
  renameAgentSession,
  streamAgentChat,
} from '../api/agent'

const props = defineProps({
  username: { type: String, default: '' },
  isAdmin: { type: Boolean, default: false },
})
const emit = defineEmits(['navigate', 'logout'])

/** 与后端 ModelEnum 的 modeCode 保持一致；/agent/chat 要求 model 必填 */
const MODEL_OPTIONS = [
  { value: 'deepseek-v4.1-flash-1017', label: 'deepseek-v4.1-flash-1017', supportsTemperature: true },
  { value: 'qwen4-max', label: 'Qwen4 Max', supportsTemperature: true },
  { value: 'glm-5.4', label: 'GLM 5.4', supportsTemperature: true },
  { value: 'kimi-k3.1-pro', label: 'Kimi K3.1 Pro', supportsTemperature: false },

]
const temperatureSupported = computed(
  () => MODEL_OPTIONS.find((item) => item.value === selectedModel.value)?.supportsTemperature !== false,
)
const SUGGESTIONS = [
  '用三句话解释 Spring Boot 自动配置原理',
  '写一段 Vue 3 组合式 API 的防抖示例',
  '解释 SSE 与 WebSocket 的区别及适用场景',
  '帮我把这段需求拆成可执行的技术清单',
]

const sessions = ref([])
const activeSessionId = ref('')
const messages = ref([])
const input = ref('')
const selectedModel = ref('qwen4-max')
const customTemperature = ref(false)
const temperature = ref(0.7)
watch(selectedModel, () => {
  if (!temperatureSupported.value) customTemperature.value = false
})
const sending = ref(false)
const sessionLoading = ref(false)
const historyLoading = ref(false)
const usageStats = ref(null)
const statsLoading = ref(false)
const sidebarCollapsed = ref(false)
const searchOpen = ref(false)
const searchKeyword = ref('')
const error = ref('')
const messageListRef = ref(null)
const textareaRef = ref(null)
const controller = ref(null)
const loadedOnce = ref(false)

const currentTitle = computed(
  () => sessions.value.find((item) => item.sessionId === activeSessionId.value)?.title || '',
)
const currentModelLabel = computed(() => modelLabel(selectedModel.value))

const filteredSessions = computed(() => {
  const keyword = searchKeyword.value.trim().toLowerCase()
  const list = keyword
    ? sessions.value.filter((item) => (item.title || '').toLowerCase().includes(keyword))
    : sessions.value
  return [...list].sort((a, b) =>
    String(b.updateTime || b.createTime || '').localeCompare(String(a.updateTime || a.createTime || '')),
  )
})

const groupedSessions = computed(() => {
  const groups = new Map()
  for (const session of filteredSessions.value) {
    const label = String(session.updateTime || session.createTime || '').slice(0, 7) || '其他'
    if (!groups.has(label)) groups.set(label, [])
    groups.get(label).push(session)
  }
  return Array.from(groups, ([label, items]) => ({ label, items }))
})

const decoratedMessages = computed(() =>
  messages.value.map((item) => ({
    ...item,
    // 流式输出期间按纯文本渲染，结束后再解析代码块与 Markdown，避免半截标记闪烁
    blocks: item.streaming
      ? [{ type: 'text', text: item.content }]
      : parseContentBlocks(item.content),
  })),
)

function modelLabel(code) {
  return MODEL_OPTIONS.find((item) => item.value === code)?.label || code || ''
}

function createSessionId() {
  if (globalThis.crypto?.randomUUID) return globalThis.crypto.randomUUID()
  return `s-${Date.now()}-${Math.random().toString(36).slice(2)}`
}

function scrollToBottom() {
  nextTick(() => {
    const el = messageListRef.value
    if (el) el.scrollTop = el.scrollHeight
  })
}

/* ---------------- 内容解析（不使用 v-html，避免 XSS） ---------------- */

function parseContentBlocks(content) {
  const text = String(content || '').replace(/\r\n/g, '\n')
  const blocks = []
  const regex = /```([a-zA-Z0-9_+#.-]*)[ \t]*\n([\s\S]*?)```/g
  let lastIndex = 0
  let match
  while ((match = regex.exec(text)) !== null) {
    if (match.index > lastIndex) {
      blocks.push({ type: 'text', text: text.slice(lastIndex, match.index) })
    }
    blocks.push({
      type: 'code',
      lang: match[1] || 'text',
      code: match[2].replace(/\n$/, ''),
    })
    lastIndex = regex.lastIndex
  }
  if (lastIndex < text.length) blocks.push({ type: 'text', text: text.slice(lastIndex) })
  return blocks.length ? blocks : [{ type: 'text', text: '' }]
}

function parseTextBlock(text) {
  return String(text || '').split('\n').map((raw) => {
    const heading = /^(#{1,4})\s+(.*)$/.exec(raw)
    const segments = []
    if (heading) {
      segments.push({ text: heading[2], bold: false })
      return { level: heading[1].length, heading: true, blank: false, segments }
    }
    const parts = raw.split(/(\*\*[^*]+\*\*)/g)
    for (const part of parts) {
      if (!part) continue
      if (part.startsWith('**') && part.endsWith('**') && part.length > 4) {
        segments.push({ text: part.slice(2, -2), bold: true })
      } else {
        segments.push({ text: part, bold: false })
      }
    }
    return { level: 0, heading: false, blank: !raw.trim(), segments }
  })
}

function thinkingSeconds(meta) {
  if (!meta?.startedAt) return 1
  const end = meta.firstChunkAt || meta.endedAt || Date.now()
  return Math.max(1, Math.round((end - meta.startedAt) / 1000))
}

/* ---------------- 打字机队列：按帧节奏输出，保证可见逐字渲染 ---------------- */

const TYPING_INTERVAL = 16
let streamOpen = false
let typing = false
let pendingText = ''
let activeAssistant = null

function scheduleTyping(target) {
  activeAssistant = target
  if (typing) return
  typing = true
  window.setTimeout(typingTick, TYPING_INTERVAL)
}

function typingTick() {
  if (!activeAssistant) {
    typing = false
    return
  }
  if (pendingText) {
    const step = pendingText.length > 600 ? 10 : pendingText.length > 240 ? 5 : 2
    activeAssistant.content += pendingText.slice(0, step)
    pendingText = pendingText.slice(step)
    activeAssistant.streaming = true
    scrollToBottom()
  }
  if (pendingText || streamOpen) {
    window.setTimeout(typingTick, TYPING_INTERVAL)
  } else {
    typing = false
    activeAssistant.streaming = false
    activeAssistant = null
  }
}

function flushPendingText() {
  if (activeAssistant && pendingText) {
    activeAssistant.content += pendingText
    pendingText = ''
    scrollToBottom()
  }
}

function stopTyping() {
  streamOpen = false
  pendingText = ''
  if (activeAssistant) {
    activeAssistant.streaming = false
    activeAssistant = null
  }
}

/* ---------------- 会话列表 ---------------- */

async function loadSessions() {
  sessionLoading.value = true
  try {
    sessions.value = (await fetchAgentSessions()) || []
  } catch (e) {
    if (!loadedOnce.value) {
      error.value = e?.message || '加载对话列表失败，请确认 AI 服务已启动'
    }
  } finally {
    sessionLoading.value = false
    loadedOnce.value = true
  }
}

async function loadHistory() {
  if (!activeSessionId.value) {
    messages.value = []
    return
  }
  historyLoading.value = true
  try {
    const [list, usageList] = await Promise.all([
      fetchAgentHistory(activeSessionId.value),
      fetchAgentUsageList(activeSessionId.value).catch(() => []),
    ])
    let usageIndex = 0
    messages.value = (list || [])
      .filter((item) => item.role === 'user' || item.role === 'assistant')
      .map((item) => {
        const usage = item.role === 'assistant' ? usageList?.[usageIndex++] || null : null
        return {
          role: item.role,
          content: item.content || '',
          streaming: false,
          meta: item.role === 'assistant'
            ? { status: 'done', startedAt: 0, firstChunkAt: 0, endedAt: 0, expanded: false, usage }
            : null,
        }
      })
    scrollToBottom()
  } catch (e) {
    error.value = e?.message || '加载历史消息失败'
    messages.value = []
  } finally {
    historyLoading.value = false
  }
}

function newChat() {
  if (sending.value) return ElMessage.warning('请等待当前回复完成')
  stopTyping()
  activeSessionId.value = createSessionId()
  messages.value = []
  input.value = ''
  error.value = ''
  nextTick(() => textareaRef.value?.focus())
}

async function selectSession(session) {
  if (sending.value) return ElMessage.warning('请等待当前回复完成')
  if (session.sessionId === activeSessionId.value) return
  stopTyping()
  activeSessionId.value = session.sessionId
  error.value = ''
  await loadHistory()
}

async function handleRename(session) {
  try {
    const { value } = await ElMessageBox.prompt('请输入新的会话标题', '重命名对话', {
      confirmButtonText: '保存',
      cancelButtonText: '取消',
      inputValue: session.title || '',
      inputValidator: (val) => Boolean(val?.trim()) || '标题不能为空',
    })
    await renameAgentSession({ sessionId: session.sessionId, title: value.trim() })
    session.title = value.trim()
    ElMessage.success('已重命名')
  } catch (e) {
    if (e !== 'cancel' && e !== 'close') {
      ElMessage.error(e?.message || '重命名失败')
    }
  }
}

async function handleDelete(session) {
  try {
    await ElMessageBox.confirm(`确定删除对话「${session.title || '新对话'}」吗？消息将一并删除。`, '提示', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteAgentSession(session.sessionId)
    if (activeSessionId.value === session.sessionId) {
      activeSessionId.value = ''
      messages.value = []
    }
    await loadSessions()
    ElMessage.success('已删除')
  } catch (e) {
    ElMessage.error(e?.message || '删除失败')
  }
}

async function handleClearMemory() {
  if (!activeSessionId.value || !messages.value.length) return
  try {
    await ElMessageBox.confirm('将清空当前对话的历史消息（会话保留），确定继续吗？', '提示', {
      type: 'warning',
      confirmButtonText: '清空',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await clearAgentMemory(activeSessionId.value)
    messages.value = []
    error.value = ''
    ElMessage.success('已清空对话记忆')
  } catch (e) {
    ElMessage.error(e?.message || '清空失败')
  }
}

function handleUserCommand(command) {
  if (command === 'logout') emit('logout')
  else if (command === 'dashboard') emit('navigate', 'dashboard')
  else if (command === 'profile') emit('navigate', 'profile')
}

/* ---------------- 工具操作 ---------------- */

async function copyText(text) {
  if (!text) return
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(text)
    } else {
      const el = document.createElement('textarea')
      el.value = text
      el.style.position = 'fixed'
      el.style.opacity = '0'
      document.body.appendChild(el)
      el.select()
      document.execCommand('copy')
      document.body.removeChild(el)
    }
    ElMessage.success('已复制')
  } catch {
    ElMessage.error('复制失败，请手动选择文本')
  }
}

function downloadText(filename, content) {
  const blob = new Blob([content], { type: 'text/plain;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename
  link.click()
  URL.revokeObjectURL(url)
}

function downloadCode(code, lang) {
  const ext = { java: 'java', js: 'js', javascript: 'js', ts: 'ts', python: 'py', sql: 'sql', json: 'json', html: 'html', css: 'css' }[lang] || 'txt'
  downloadText(`snippet.${ext}`, code)
  ElMessage.success('已下载代码')
}

function exportConversation() {
  if (!messages.value.length) return ElMessage.warning('当前对话暂无内容')
  const md = messages.value
    .map((item) => `## ${item.role === 'user' ? '我' : 'AI 助手'}\n\n${item.content}`)
    .join('\n\n---\n\n')
  const title = currentTitle.value || '新对话'
  const blob = new Blob([`# ${title}\n\n${md}`], { type: 'text/markdown;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `${title.replace(/[\\/:*?"<>|]/g, '_')}.md`
  link.click()
  URL.revokeObjectURL(url)
  ElMessage.success('已导出对话')
}

/* ---------------- 流式对话：POST /agent/chat ---------------- */

async function sendMessage() {
  const text = input.value.trim()
  if (!text || sending.value) return

  const sessionId = activeSessionId.value || createSessionId()
  activeSessionId.value = sessionId
  messages.value.push({ role: 'user', content: text, meta: null })
  messages.value.push({
    role: 'assistant',
    content: '',
    streaming: false,
    model: selectedModel.value,
    meta: {
      status: 'thinking',
      startedAt: Date.now(),
      firstChunkAt: 0,
      endedAt: 0,
      expanded: false,
      usage: null,
    },
  })
  // 必须从 ref 数组取回响应式代理；直接持有 push 前的原始对象修改不会触发 Vue 重渲染
  const assistant = messages.value[messages.value.length - 1]
  input.value = ''
  error.value = ''
  sending.value = true
  streamOpen = true
  const abortController = new AbortController()
  controller.value = abortController
  scrollToBottom()

  let refreshed = false
  try {
    await streamAgentChat(
      {
        sessionId,
        message: text,
        model: selectedModel.value,
        temperature: customTemperature.value && temperatureSupported.value ? temperature.value : null,
      },
      {
        signal: abortController.signal,
        onUsage(usage) {
          assistant.meta.usage = usage
        },
        onChunk(chunk) {
          pendingText += chunk
          scheduleTyping(assistant)
          if (!assistant.meta.firstChunkAt) {
            assistant.meta.firstChunkAt = Date.now()
            assistant.meta.status = 'done'
          }
          // 首块到达说明后端已创建会话，刷新一次列表即可显示新对话
          if (!refreshed) {
            refreshed = true
            loadSessions()
          }
          scrollToBottom()
        },
      },
    )
    if (!refreshed) await loadSessions()
  } catch (e) {
    if (e?.name === 'AbortError') {
      stopTyping()
      ElMessage.info('已停止生成')
    } else {
      flushPendingText()
      stopTyping()
      assistant.content += (assistant.content ? '\n\n' : '') + `请求失败：${e?.message || '未知错误'}`
      assistant.failed = true
      error.value = e?.message || '对话失败，请稍后重试'
    }
    assistant.meta.status = 'done'
  } finally {
    assistant.meta.endedAt = Date.now()
    // 正常结束时由 typingTick 排空队列后再关闭光标；异常分支已提前 stopTyping
    if (!typing) {
      assistant.streaming = false
      activeAssistant = null
    }
    streamOpen = false
    sending.value = false
    controller.value = null
    scrollToBottom()
    nextTick(() => textareaRef.value?.focus())
  }
}

function stopStream() {
  controller.value?.abort()
}

async function loadUsageStats() {
  statsLoading.value = true
  try {
    usageStats.value = await fetchAgentUsageStats()
  } catch (e) {
    ElMessage.error(e?.message || '加载用量统计失败')
  } finally {
    statsLoading.value = false
  }
}

onMounted(() => {
  sidebarCollapsed.value = window.matchMedia('(max-width: 768px)').matches
  loadSessions()
})

onBeforeUnmount(() => {
  controller.value?.abort()
  stopTyping()
})
</script>

<template>
  <div class="assistant-shell">
    <!-- 左侧会话栏：按月分组，可收起 -->
    <aside v-show="!sidebarCollapsed" class="sidebar">
      <div class="sidebar-top">
        <div class="brand">
          <span class="brand-dot">AI</span>
          <span class="brand-name">智能助手</span>
        </div>
        <div class="sidebar-top-actions">
          <el-button link :icon="Search" title="搜索对话" @click="searchOpen = !searchOpen" />
          <el-button link :icon="Fold" title="收起侧栏" @click="sidebarCollapsed = true" />
        </div>
      </div>

      <div class="new-chat-wrap">
        <button type="button" class="new-chat-btn" @click="newChat">
          <el-icon>
            <Plus />
          </el-icon>
          <span>开启新对话</span>
        </button>
      </div>

      <div v-if="searchOpen" class="search-wrap">
        <el-input v-model="searchKeyword" size="small" clearable :prefix-icon="Search" placeholder="搜索对话标题" />
      </div>

      <div v-loading="sessionLoading" class="session-scroll">
        <div v-for="group in groupedSessions" :key="group.label" class="session-group">
          <div class="group-label">{{ group.label }}</div>
          <div v-for="session in group.items" :key="session.sessionId" class="session-row"
            :class="{ active: session.sessionId === activeSessionId }" @click="selectSession(session)">
            <span class="session-title">{{ session.title || '新对话' }}</span>
            <el-dropdown trigger="click"
              @command="(cmd) => cmd === 'rename' ? handleRename(session) : handleDelete(session)">
              <el-button link class="session-more" :icon="MoreFilled" @click.stop />
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="rename" :icon="EditPen">重命名</el-dropdown-item>
                  <el-dropdown-item command="delete" :icon="Delete" divided>删除</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </div>
        <div v-if="!groupedSessions.length && !sessionLoading" class="sidebar-empty">
          {{ searchKeyword ? '没有匹配的对话' : '暂无历史对话' }}
        </div>
      </div>

      <div class="sidebar-footer">
        <el-avatar :size="28" class="footer-avatar" :icon="User" />
        <span class="footer-name">{{ username || '用户' }}</span>
        <el-dropdown trigger="click" @command="handleUserCommand">
          <el-button link class="footer-more" :icon="MoreFilled" />
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="profile" :icon="User">个人中心</el-dropdown-item>
              <el-dropdown-item v-if="isAdmin" command="dashboard" :icon="HomeFilled">返回工作台</el-dropdown-item>
              <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </aside>

    <!-- 右侧主对话区 -->
    <main class="main-area">
      <header class="topbar">
        <div class="topbar-left">
          <el-button v-if="sidebarCollapsed" link :icon="Expand" title="展开侧栏" @click="sidebarCollapsed = false" />
          <span class="topbar-title">{{ activeSessionId ? currentTitle || '新对话' : '新对话' }}</span>
        </div>
        <div class="topbar-right">
          <el-popover placement="bottom-end" :width="300" trigger="click" @show="loadUsageStats">
            <template #reference>
              <el-button link :icon="DataAnalysis" title="Token 用量统计" />
            </template>
            <div v-loading="statsLoading" class="usage-panel">
              <div class="usage-title">我的 Token 用量</div>
              <template v-if="usageStats">
                <div class="usage-row"><span>问答次数</span><strong>{{ usageStats.totalRequests }}</strong></div>
                <div class="usage-row"><span>累计输入</span><strong>{{ usageStats.totalInputTokens || '—' }}</strong></div>
                <div class="usage-row"><span>累计输出</span><strong>{{ usageStats.totalOutputTokens || '—' }}</strong></div>
                <div class="usage-row"><span>累计总量</span><strong>{{ usageStats.totalTokens || '—' }}</strong></div>
                <div v-if="usageStats.byModel?.length" class="usage-models">
                  <div v-for="item in usageStats.byModel" :key="item.modelName" class="usage-model-row">
                    <span>{{ item.modelName }}</span>
                    <strong>{{ item.totalTokens || '—' }}</strong>
                  </div>
                </div>
              </template>
              <div v-else class="usage-empty">暂无统计</div>
            </div>
          </el-popover>
          <el-button link :icon="HomeFilled" title="返回工作台" @click="emit('navigate', 'dashboard')" />
          <el-button link :icon="Share" title="导出对话" @click="exportConversation" />
        </div>
      </header>

      <div ref="messageListRef" v-loading="historyLoading" class="chat-scroll">
        <div class="chat-column">
          <div v-if="error" class="error-banner">
            <span>{{ error }}</span>
            <el-button link type="danger" @click="error = ''">关闭</el-button>
          </div>

          <div v-if="!messages.length" class="welcome">
            <div class="welcome-mark">AI</div>
            <h1>有什么可以帮您？</h1>
            <p>当前模型 {{ currentModelLabel }} · 支持 SSE 流式输出与多轮对话</p>
            <div class="prompt-grid">
              <button v-for="prompt in SUGGESTIONS" :key="prompt" type="button" class="prompt-card"
                @click="input = prompt; textareaRef?.focus()">
                {{ prompt }}
              </button>
            </div>
          </div>

          <template v-for="(message, index) in decoratedMessages" :key="index">
            <div v-if="message.role === 'user'" class="user-row">
              <div class="user-bubble">{{ message.content }}</div>
            </div>

            <div v-else class="assistant-row">
              <div v-if="message.meta" class="think-block">
                <button type="button" class="think-toggle" @click="message.meta.expanded = !message.meta.expanded">
                  <el-icon class="think-icon">
                    <Setting />
                  </el-icon>
                  <span>
                    {{ message.meta.status === 'thinking'
                      ? '思考中…'
                      : `已思考（用时 ${thinkingSeconds(message.meta)} 秒）` }}
                  </span>
                  <el-icon class="think-arrow" :class="{ open: message.meta.expanded }">
                    <ArrowDown />
                  </el-icon>
                </button>
                <div v-if="message.meta.expanded" class="think-detail">
                  <div>模型：{{ modelLabel(message.model) }}</div>
                  <div v-if="message.meta.firstChunkAt">
                    首字响应：{{ Math.max(1, Math.round((message.meta.firstChunkAt - message.meta.startedAt) / 1000)) }} 秒
                  </div>
                  <div v-if="message.meta.endedAt">
                    总耗时：{{ Math.max(1, Math.round((message.meta.endedAt - message.meta.startedAt) / 1000)) }} 秒
                  </div>
                  <div v-if="message.meta.usage">
                    Token：输入 {{ message.meta.usage.inputTokens ?? '—' }} · 输出
                    {{ message.meta.usage.outputTokens ?? '—' }} · 合计
                    {{ message.meta.usage.totalTokens ?? '—' }}
                  </div>
                </div>
              </div>

              <div class="answer-body">
                <template v-for="(block, blockIndex) in message.blocks" :key="blockIndex">
                  <div v-if="block.type === 'code'" class="code-card">
                    <div class="code-head">
                      <span class="code-lang">{{ block.lang }}</span>
                      <div class="code-actions">
                        <button type="button" @click="copyText(block.code)">
                          <el-icon>
                            <DocumentCopy />
                          </el-icon> 复制
                        </button>
                        <button type="button" @click="downloadCode(block.code, block.lang)">
                          <el-icon>
                            <Download />
                          </el-icon> 下载
                        </button>
                      </div>
                    </div>
                    <pre class="code-pre"><code>{{ block.code }}</code></pre>
                  </div>
                  <div v-else class="text-block">
                    <template v-for="(line, lineIndex) in parseTextBlock(block.text)" :key="lineIndex">
                      <div v-if="line.blank" class="blank-line" />
                      <div v-else :class="['text-line', line.heading ? `heading-${line.level}` : '']">
                        <template v-for="(segment, segIndex) in line.segments" :key="segIndex">
                          <strong v-if="segment.bold">{{ segment.text }}</strong>
                          <template v-else>{{ segment.text }}</template>
                        </template>
                      </div>
                    </template>
                  </div>
                </template>
                <span
                  v-if="sending && index === decoratedMessages.length - 1 && (message.streaming || !message.content)"
                  class="typing-cursor" />
              </div>

              <div v-if="!message.streaming && !message.failed && message.content" class="answer-actions">
                <button type="button" @click="copyText(message.content)">
                  <el-icon>
                    <DocumentCopy />
                  </el-icon> 复制
                </button>
                <button v-if="index === decoratedMessages.length - 1 && messages.length > 1 && activeSessionId"
                  type="button" @click="handleClearMemory">
                  <el-icon>
                    <Delete />
                  </el-icon> 清空记忆
                </button>
              </div>
            </div>
          </template>
        </div>
      </div>

      <!-- 悬浮圆角输入卡片 -->
      <footer class="composer-wrap">
        <div class="composer-column">
          <div class="composer-card">
            <textarea ref="textareaRef" v-model="input" class="composer-textarea" rows="2" :disabled="sending"
              placeholder="给 AI 助手发送消息" @keydown.enter.exact.prevent="sendMessage" />
            <div class="composer-toolbar">
              <div class="toolbar-left">
                <el-select v-model="selectedModel" size="small" class="model-pill" :disabled="sending"
                  placeholder="选择模型">
                  <el-option v-for="item in MODEL_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
                </el-select>
                <el-popover placement="top-start" :width="250" trigger="click">
                  <template #reference>
                    <button type="button" class="tool-pill" :disabled="sending">
                      <el-icon>
                        <Setting />
                      </el-icon> 参数
                      <span v-if="customTemperature && temperatureSupported" class="temp-hint">{{ temperature.toFixed(1)
                        }}</span>
                    </button>
                  </template>
                  <div class="temp-panel">
                    <div class="temp-head">
                      <span>自定义温度</span>
                      <el-switch v-model="customTemperature" size="small"
                        :disabled="sending || !temperatureSupported" />
                    </div>
                    <div class="temp-slider-row">
                      <el-slider v-model="temperature" :min="0" :max="1.9" :step="0.1"
                        :disabled="!customTemperature || sending || !temperatureSupported" />
                      <span class="temp-value">{{ temperature.toFixed(1) }}</span>
                    </div>
                    <div class="temp-tip">
                      {{ temperatureSupported ? '温度越高回答越随机；关闭时使用模型默认温度（0~2）' : '当前模型不支持自定义温度，将使用模型默认参数' }}
                    </div>
                  </div>
                </el-popover>
              </div>
              <div class="toolbar-right">
                <el-button v-if="sending" class="round-btn stop-btn" type="danger" plain :icon="VideoPause" title="停止生成"
                  @click="stopStream" />
                <el-button class="round-btn send-btn" type="primary" :icon="ArrowUp"
                  :disabled="!input.trim() || sending" title="发送" @click="sendMessage" />
              </div>
            </div>
          </div>
          <div class="composer-footnote">内容由 AI 生成，请仔细甄别</div>
        </div>
      </footer>
    </main>
  </div>
</template>

<style scoped>
.assistant-shell {
  display: flex;
  height: 100vh;
  background: #ffffff;
  color: #1f2329;
  font-family: 'Helvetica Neue', Helvetica, 'PingFang SC', 'Microsoft YaHei', Arial, sans-serif;
  overflow: hidden;
}

/* ---------------- 左侧会话栏 ---------------- */
.sidebar {
  width: 216px;
  flex-shrink: 0;
  background: #f8f9fb;
  border-right: 1px solid #eef0f4;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.sidebar-top {
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 12px 0 16px;
  flex-shrink: 0;
}

.brand {
  display: flex;
  align-items: center;
  gap: 8px;
}

.brand-dot {
  width: 26px;
  height: 26px;
  border-radius: 8px;
  background: linear-gradient(135deg, #4d6bfe, #7c94ff);
  color: #ffffff;
  font-size: 11px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.brand-name {
  font-size: 15px;
  font-weight: 600;
  color: #2b303b;
  letter-spacing: -0.2px;
}

.sidebar-top-actions {
  display: flex;
  align-items: center;
  gap: 2px;
}

.sidebar-top-actions :deep(.el-button) {
  color: #8a90a0;
  padding: 6px;
}

.sidebar-top-actions :deep(.el-button):hover {
  color: #4d6bfe;
  background: #eef1ff;
}

.new-chat-wrap {
  padding: 4px 14px 12px;
  flex-shrink: 0;
}

.new-chat-btn {
  width: 100%;
  height: 38px;
  border: 1px solid #e2e6ef;
  border-radius: 19px;
  background: #ffffff;
  color: #2b303b;
  font-size: 13px;
  font-weight: 500;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  cursor: pointer;
  transition: all 0.18s ease;
}

.new-chat-btn:hover {
  border-color: #b9c6ff;
  color: #4d6bfe;
  box-shadow: 0 2px 10px rgba(77, 107, 254, 0.08);
}

.search-wrap {
  padding: 0 14px 10px;
  flex-shrink: 0;
}

.search-wrap :deep(.el-input__wrapper) {
  border-radius: 14px;
  box-shadow: 0 0 0 1px #e2e6ef inset;
}

.session-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 0 10px 12px;
}

.session-group {
  margin-bottom: 10px;
}

.group-label {
  font-size: 11px;
  color: #9ca2b0;
  padding: 8px 10px 4px;
  letter-spacing: 0.3px;
}

.session-row {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 8px 10px;
  border-radius: 8px;
  cursor: pointer;
  color: #4b5262;
  font-size: 13px;
  transition: background-color 0.15s;
}

.session-row:hover {
  background: #eef0f5;
}

.session-row.active {
  background: #e8edff;
  color: #2d48c8;
  font-weight: 500;
}

.session-title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.session-more {
  opacity: 0;
  color: #8a90a0;
  padding: 2px;
  height: auto;
}

.session-row:hover .session-more,
.session-row.active .session-more {
  opacity: 1;
}

.sidebar-empty {
  font-size: 12px;
  color: #a8adb9;
  text-align: center;
  padding: 24px 8px;
}

.sidebar-footer {
  height: 54px;
  flex-shrink: 0;
  border-top: 1px solid #eceff4;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 12px 0 16px;
}

.footer-avatar {
  background: #dfe6ff;
  color: #4d6bfe;
  font-size: 12px;
}

.footer-name {
  flex: 1;
  min-width: 0;
  font-size: 13px;
  color: #4b5262;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.footer-more {
  color: #8a90a0;
  padding: 4px;
  height: auto;
}

/* ---------------- 主对话区 ---------------- */
.main-area {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  min-height: 0;
  background: #ffffff;
}

.topbar {
  height: 56px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 20px;
}

.topbar-left,
.topbar-right {
  display: flex;
  align-items: center;
  gap: 6px;
}

.topbar-title {
  font-size: 15px;
  font-weight: 600;
  color: #2b303b;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 60vw;
}

.topbar-right :deep(.el-button) {
  color: #8a90a0;
  padding: 7px;
}

.topbar-right :deep(.el-button):hover {
  color: #4d6bfe;
  background: #f2f4ff;
}

.usage-panel {
  font-size: 13px;
  color: #4b5262;
}

.usage-title {
  font-size: 14px;
  font-weight: 600;
  color: #2b303b;
  margin-bottom: 10px;
}

.usage-row,
.usage-model-row {
  display: flex;
  justify-content: space-between;
  padding: 4px 0;
}

.usage-row strong,
.usage-model-row strong {
  color: #2d48c8;
  font-variant-numeric: tabular-nums;
}

.usage-models {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid #eef0f4;
  color: #7c879c;
  font-size: 12px;
  max-height: 160px;
  overflow-y: auto;
}

.usage-empty {
  color: #a8adb9;
  font-size: 12px;
}

.chat-scroll {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
}

.chat-column {
  max-width: 780px;
  margin: 0 auto;
  padding: 16px 24px 36px;
}

.error-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 9px 14px;
  margin-bottom: 16px;
  border-radius: 10px;
  background: #fff2f0;
  border: 1px solid #ffccc7;
  color: #cf1322;
  font-size: 13px;
}

/* ---------------- 欢迎态 ---------------- */
.welcome {
  min-height: min(48vh, 380px);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  text-align: center;
  padding: 20px 0;
}

.welcome-mark {
  width: 48px;
  height: 48px;
  border-radius: 14px;
  background: linear-gradient(135deg, #4d6bfe, #7c94ff);
  color: #ffffff;
  font-size: 18px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 18px;
  box-shadow: 0 8px 24px rgba(77, 107, 254, 0.22);
}

.welcome h1 {
  margin: 0 0 8px;
  font-size: 26px;
  font-weight: 600;
  color: #1f2329;
}

.welcome p {
  margin: 0 0 28px;
  font-size: 13px;
  color: #9096a3;
}

.prompt-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  width: 100%;
  max-width: 620px;
}

.prompt-card {
  text-align: left;
  padding: 13px 15px;
  border: 1px solid #e9ecf3;
  border-radius: 12px;
  background: #fafbfd;
  color: #4b5262;
  font-size: 13px;
  line-height: 1.5;
  cursor: pointer;
  transition: all 0.16s ease;
}

.prompt-card:hover {
  border-color: #c3ceff;
  background: #f4f6ff;
  color: #2d48c8;
}

/* ---------------- 消息流 ---------------- */
.user-row {
  display: flex;
  justify-content: flex-end;
  margin: 18px 0 24px;
}

.user-bubble {
  max-width: 78%;
  padding: 11px 16px;
  border-radius: 18px 18px 4px 18px;
  background: #eef2ff;
  color: #2b303b;
  font-size: 14px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

.assistant-row {
  margin: 0 0 28px;
}

.think-block {
  margin-bottom: 14px;
}

.think-toggle {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  border: none;
  background: transparent;
  padding: 2px 0;
  color: #7c879c;
  font-size: 12px;
  cursor: pointer;
}

.think-toggle:hover {
  color: #4d6bfe;
}

.think-icon {
  color: #4d6bfe;
}

.think-arrow {
  transition: transform 0.18s ease;
}

.think-arrow.open {
  transform: rotate(180deg);
}

.think-detail {
  margin-top: 8px;
  padding: 10px 14px;
  border-left: 2px solid #dfe5f5;
  background: #fafbfe;
  color: #8a90a0;
  font-size: 12px;
  line-height: 1.8;
  border-radius: 0 8px 8px 0;
}

.text-block {
  font-size: 14.5px;
  line-height: 1.78;
  color: #1f2329;
  word-break: break-word;
}

.text-line {
  white-space: pre-wrap;
}

.blank-line {
  height: 10px;
}

.heading-1 {
  font-size: 22px;
  font-weight: 700;
  line-height: 1.4;
  margin: 8px 0;
}

.heading-2 {
  font-size: 19px;
  font-weight: 700;
  line-height: 1.45;
  margin: 6px 0;
}

.heading-3 {
  font-size: 16px;
  font-weight: 600;
  margin: 4px 0;
}

.heading-4 {
  font-size: 15px;
  font-weight: 600;
  margin: 4px 0;
}

.text-line strong {
  font-weight: 700;
}

.typing-cursor {
  display: inline-block;
  width: 7px;
  height: 15px;
  margin-left: 3px;
  vertical-align: text-bottom;
  background-color: #4d6bfe;
  animation: blink 1s step-end infinite;
}

@keyframes blink {
  50% {
    opacity: 0;
  }
}

.code-card {
  margin: 16px 0;
  border: 1px solid #edf0f5;
  border-radius: 10px;
  background: #f7f8fa;
  overflow: hidden;
}

.code-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 14px;
  border-bottom: 1px solid #edf0f5;
  font-size: 12px;
  color: #8a90a0;
}

.code-actions {
  display: flex;
  align-items: center;
  gap: 14px;
}

.code-actions button,
.answer-actions button {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: none;
  background: transparent;
  color: #8a90a0;
  font-size: 12px;
  padding: 2px 0;
  cursor: pointer;
}

.code-actions button:hover,
.answer-actions button:hover {
  color: #4d6bfe;
}

.code-pre {
  margin: 0;
  padding: 14px 16px;
  overflow-x: auto;
  font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', Menlo, monospace;
  font-size: 13px;
  line-height: 1.65;
  color: #2b303b;
  tab-size: 4;
}

.answer-actions {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-top: 10px;
}

/* ---------------- 悬浮输入卡片 ---------------- */
.composer-wrap {
  flex-shrink: 0;
  padding: 0 24px 12px;
  background: linear-gradient(to top, #ffffff 72%, rgba(255, 255, 255, 0));
}

.composer-column {
  max-width: 780px;
  margin: 0 auto;
}

.composer-card {
  border: 1px solid #dfe5f5;
  border-radius: 22px;
  background: #ffffff;
  box-shadow: 0 6px 24px rgba(30, 50, 110, 0.06);
  padding: 12px 14px 10px;
  transition: border-color 0.18s, box-shadow 0.18s;
}

.composer-card:focus-within {
  border-color: #b8c6ff;
  box-shadow: 0 6px 26px rgba(77, 107, 254, 0.12);
}

.composer-textarea {
  display: block;
  width: 100%;
  border: none;
  outline: none;
  resize: none;
  background: transparent;
  font-family: inherit;
  font-size: 14.5px;
  line-height: 1.6;
  color: #1f2329;
  min-height: 48px;
  max-height: 180px;
}

.composer-textarea::placeholder {
  color: #a4aab6;
}

.composer-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 6px;
}

.toolbar-left,
.toolbar-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.model-pill {
  width: 136px;
}

.model-pill :deep(.el-select__wrapper) {
  min-height: 28px;
  border-radius: 14px;
  background: #eef2ff;
  box-shadow: none;
  padding: 0 10px;
}

.model-pill :deep(.el-select__selected-item) {
  color: #4d6bfe;
  font-size: 12px;
  font-weight: 500;
}

.tool-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 28px;
  padding: 0 11px;
  border: none;
  border-radius: 14px;
  background: #f2f4f8;
  color: #6b7283;
  font-size: 12px;
  cursor: pointer;
}

.tool-pill:hover:not(:disabled) {
  background: #e9edff;
  color: #4d6bfe;
}

.tool-pill:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.temp-hint {
  color: #4d6bfe;
  font-variant-numeric: tabular-nums;
}

.temp-panel {
  font-size: 13px;
  color: #606266;
}

.temp-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.temp-slider-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.temp-slider-row :deep(.el-slider) {
  flex: 1;
}

.temp-value {
  width: 28px;
  text-align: right;
  color: #4d6bfe;
  font-variant-numeric: tabular-nums;
}

.temp-tip {
  font-size: 12px;
  color: #909399;
  line-height: 1.5;
  margin-top: 6px;
}

.round-btn {
  width: 32px;
  height: 32px;
  padding: 0;
  border-radius: 50%;
}

.send-btn {
  background: #4d6bfe;
  border-color: #4d6bfe;
}

.send-btn:disabled {
  background: #c7d2fe;
  border-color: #c7d2fe;
  color: #ffffff;
}

.composer-footnote {
  text-align: center;
  font-size: 11px;
  color: #a8adb9;
  margin-top: 8px;
}

@media (max-width: 768px) {
  .sidebar {
    position: absolute;
    z-index: 20;
    height: 100vh;
    box-shadow: 6px 0 24px rgba(20, 30, 60, 0.1);
  }

  .topbar {
    height: 48px;
    padding: 0 12px;
  }

  .topbar-title {
    font-size: 14px;
  }

  .chat-column {
    padding: 12px 14px 28px;
  }

  .prompt-grid {
    grid-template-columns: 1fr;
  }

  .composer-wrap {
    padding: 0 12px 10px;
  }

  .model-pill {
    width: 118px;
  }
}
</style>
