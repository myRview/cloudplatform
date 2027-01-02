<script setup>
import {
  computed,
  nextTick,
  onBeforeUnmount,
  onMounted,
  reactive,
  ref,
  toValue,
  watch,
} from 'vue'
import { ElMessage } from 'element-plus'
import {
  Hide,
  Key,
  Lock,
  MagicStick,
  Message,
  Phone,
  TrendCharts,
  User,
  View,
} from '@element-plus/icons-vue'
import { getCaptcha, login, sendVerifyCode } from '../api/auth'
import { setCachedUser, setToken } from '../utils/auth'

const emit = defineEmits(['success', 'go-register'])

const PAGE_TITLE = '登录 · CloudPlatform'
const BASE_TITLE = 'CloudPlatform 管理平台'
const PHONE_PATTERN = /^1[3-9]\d{9}$/
const CODE_PATTERN = /^\d{6}$/
const CODE_INTERVAL = 60
const COUNTDOWN_TICK = 250

const LOGIN_MODES = [
  {
    value: 'username',
    label: '用户名登录',
    fieldLabel: '用户名',
    placeholder: '请输入用户名',
    icon: User,
    autocomplete: 'username',
    needsCode: false,
  },
  {
    value: 'phone',
    label: '手机号登录',
    fieldLabel: '手机号',
    placeholder: '请输入 11 位手机号',
    icon: Phone,
    autocomplete: 'tel',
    inputmode: 'numeric',
    maxlength: 11,
    needsCode: true,
  },
  {
    value: 'email',
    label: '邮箱登录',
    fieldLabel: '邮箱',
    placeholder: '请输入邮箱地址',
    icon: Message,
    autocomplete: 'email',
    needsCode: true,
  },
]

const CREDENTIAL_TYPES = [
  { value: 'password', label: '密码登录' },
  { value: 'code', label: '验证码登录' },
]

const formRef = ref()
const accountInput = ref()
const codeInput = ref()
const passwordInput = ref()
const captchaInput = ref()
const loading = ref(false)
const pwdVisible = ref(false)
// 校验进行中的同步闸门：validate() 是异步的，仅靠 loading 挡不住连点
let pending = false

const form = reactive({
  // 默认使用用户名密码登录
  loginMode: 'username',
  // 手机号/邮箱下的凭据二选一，默认密码登录
  credentialType: 'password',
  account: '',
  code: '',
  password: '',
  captchaKey: '',
  captchaCode: '',
  remember: true,
})

// 登录图形验证码状态（开场即展示，密码登录与发送短信/邮件验证码前均需校验）
const captchaLoading = ref(false)
const captcha = ref({ key: '', image: '' })
let captchaRetryTimer = null

// 后端验证码发送状态（验证码由 MQ 消费端生成并写入 Redis）
const sending = ref(false)
const sentMode = ref('')
const sentTarget = ref('')
const countdown = ref(0)
/** 提示条状态：idle 未发送 / sent 已发送 / stale 账号变更后失效 */
const hintState = ref('idle')

// 独立 aria-live 区域（视觉隐藏）
const liveForm = ref('')
const liveCode = ref('')

let countdownTimer = null
let deadline = 0

const currentMode = computed(
  () => LOGIN_MODES.find((item) => item.value === form.loginMode) || LOGIN_MODES[0],
)
const needsCode = computed(() => currentMode.value.needsCode)
const isCodeCredential = computed(
  () => needsCode.value && form.credentialType === 'code',
)
/** 输入完整 4 位图形验证码后才允许发起发码请求（正确性仍由后端一次性校验） */
const canSendCode = computed(
  () =>
    countdown.value === 0 &&
    !sending.value &&
    !loading.value &&
    Boolean(form.captchaKey) &&
    /^[A-Za-z0-9]{4}$/.test(form.captchaCode),
)

const sentModeLabel = computed(() =>
  (sentMode.value || form.loginMode) === 'phone' ? '手机号' : '邮箱',
)
const sentChannel = computed(() =>
  (sentMode.value || form.loginMode) === 'phone' ? '短信' : '邮件',
)
const staleLabel = computed(() => (form.loginMode === 'phone' ? '手机号' : '邮箱'))

/** 138****8000 / a***@example.com */
const maskedAccount = computed(() => {
  const target = sentTarget.value
  if (!target) return ''
  if (sentMode.value === 'phone') {
    return `${target.slice(0, 3)}****${target.slice(-4)}`
  }
  const at = target.indexOf('@')
  return at > 0 ? `${target.slice(0, 1)}***${target.slice(at)}` : target
})

const rules = computed(() => {
  const accountRules = [
    { required: true, message: `请输入${currentMode.value.fieldLabel}`, trigger: 'blur' },
  ]
  if (form.loginMode === 'phone') {
    accountRules.push({
      pattern: PHONE_PATTERN,
      message: '请输入正确的 11 位手机号',
      trigger: 'blur',
    })
  } else if (form.loginMode === 'email') {
    accountRules.push({ type: 'email', message: '请输入正确的邮箱地址', trigger: 'blur' })
  }

  const result = { account: accountRules }

  if (isCodeCredential.value) {
    result.code = [
      { required: true, message: '请输入验证码', trigger: 'blur' },
      { pattern: CODE_PATTERN, message: '请输入 6 位数字验证码', trigger: 'blur' },
    ]
  } else {
    result.password = [{ required: true, message: '请输入密码', trigger: 'blur' }]
  }
  result.captchaCode = [
    { required: true, message: '请输入图形验证码', trigger: 'blur' },
    { pattern: /^[A-Za-z0-9]{4}$/, message: '请输入 4 位图形验证码', trigger: 'blur' },
  ]
  return result
})

/* ---------------- 播报 ---------------- */
function announceForm(text) {
  liveForm.value = ''
  nextTick(() => {
    liveForm.value = text
  })
}

function announceCode(text) {
  liveCode.value = ''
  nextTick(() => {
    liveCode.value = text
  })
}

/* ---------------- 倒计时（基于 deadline，不做递减计数） ---------------- */
function stopCountdown() {
  if (countdownTimer) {
    clearInterval(countdownTimer)
    countdownTimer = null
  }
  deadline = 0
  countdown.value = 0
}

function startCountdown() {
  stopCountdown()
  deadline = Date.now() + CODE_INTERVAL * 1000
  countdown.value = CODE_INTERVAL
  countdownTimer = window.setInterval(() => {
    const remain = Math.ceil((deadline - Date.now()) / 1000)
    if (remain <= 0) {
      stopCountdown()
      announceCode('可重新获取验证码')
      return
    }
    if (remain !== countdown.value) countdown.value = remain
  }, COUNTDOWN_TICK)
}

function resetCodeState() {
  stopCountdown()
  sentMode.value = ''
  sentTarget.value = ''
  form.code = ''
  hintState.value = 'idle'
}

/* ---------------- 图形验证码（常驻展示，一次性消费） ---------------- */
function clearCaptchaCode() {
  form.captchaCode = ''
  formRef.value?.clearValidate('captchaCode')
}

async function loadCaptcha(retryOnRateLimit = true) {
  if (captchaLoading.value) return
  captchaLoading.value = true
  try {
    const data = await getCaptcha()
    captcha.value = data || { key: '', image: '' }
    form.captchaKey = captcha.value.key || ''
    form.captchaCode = ''
    formRef.value?.clearValidate('captchaCode')
  } catch (error) {
    // 后端按 IP 限制 1 次/秒，消费后立即刷新可能撞上限流，延迟重试一次
    if (retryOnRateLimit && /频繁/.test(error?.message || '')) {
      captchaRetryTimer = window.setTimeout(() => {
        captchaRetryTimer = null
        loadCaptcha(false)
      }, 1100)
      return
    }
    ElMessage.error(error?.message || '图形验证码获取失败，请稍后重试')
  } finally {
    captchaLoading.value = false
  }
}

/** 图形验证码错误/过期/已消费后：清空输入并换取新图 */
async function refreshCaptcha(focusCaptcha = true) {
  clearCaptchaCode()
  await loadCaptcha()
  if (focusCaptcha) nextTick(() => captchaInput.value?.focus())
}

/** 仅允许 4 位字母数字，自动转大写（后端忽略大小写） */
function handleCaptchaInput(value) {
  const cleaned = String(value ?? '').replace(/[^A-Za-z0-9]/g, '').toUpperCase().slice(0, 4)
  if (cleaned !== value) form.captchaCode = cleaned
}

/** 账号变化导致已发验证码失效：立即停表、清码、提示条转警告态 */
function invalidateCode() {
  stopCountdown()
  sentMode.value = ''
  sentTarget.value = ''
  form.code = ''
  hintState.value = 'stale'
  formRef.value?.clearValidate('code')
}

watch(
  () => form.account.trim(),
  (next) => {
    if (!sentTarget.value) return
    if (next === sentTarget.value) return
    invalidateCode()
  },
)

/* ---------------- 切换登录方式 / 凭证 ---------------- */
function isDesktopPointer() {
  return (
    typeof window.matchMedia === 'function' &&
    window.matchMedia('(hover: hover) and (pointer: fine)').matches
  )
}

async function handleModeChange(value) {
  const hadAccount = form.account.trim().length > 0
  const next = LOGIN_MODES.find((item) => item.value === value) || LOGIN_MODES[0]
  form.account = ''
  form.password = ''
  form.credentialType = 'password'
  pwdVisible.value = false
  resetCodeState()
  // 图形验证码常驻且尚未消费，切换登录方式时保留已输入的答案
  // 等动态 rules 与表单项更新完成后再清空，避免切换瞬间冒出必填提示
  await nextTick()
  formRef.value?.clearValidate()
  if (hadAccount) announceForm(`已切换为${next.label}，账号与密码已清空`)
  // 触屏不自动聚焦，避免弹出软键盘
  if (isDesktopPointer()) accountInput.value?.focus()
}

async function handleCredentialChange() {
  // 不清空密码/验证码、不打断倒计时：字段被隐藏后清空属于「看不见的丢失」
  await nextTick()
  formRef.value?.clearValidate(['password', 'code'])
}

/* ---------------- 验证码发送（后端通过 MQ 生成并写入 Redis） ---------------- */
/** 验证码仅允许 6 位数字：过滤输入/粘贴中的非数字字符 */
function handleCodeInput(value) {
  const digits = String(value ?? '').replace(/\D/g, '').slice(0, 6)
  if (digits !== value) form.code = digits
}

async function handleSendCode() {
  if (countdown.value > 0 || sending.value || loading.value) return
  try {
    await formRef.value.validateField(['account', 'captchaCode'])
  } catch {
    const invalid = formRef.value?.fields?.find(
      (field) => toValue(field.validateState) === 'error',
    )
    if (invalid?.prop === 'captchaCode') {
      captchaInput.value?.focus()
    } else {
      accountInput.value?.focus()
    }
    return
  }

  const target = form.account.trim()
  const type = form.loginMode === 'phone' ? 'PHONE' : 'EMAIL'
  sending.value = true
  try {
    await sendVerifyCode({
      target,
      type,
      captchaKey: form.captchaKey,
      captchaCode: form.captchaCode.trim(),
    })
    sentMode.value = form.loginMode
    sentTarget.value = target
    form.code = ''
    await nextTick()
    formRef.value?.clearValidate('code')
    hintState.value = 'sent'
    startCountdown()
    // 图形验证码已被一次性消费，换一张供后续重发或切换密码登录使用
    refreshCaptcha(false)
    ElMessage.success('验证码已发送，请注意查收')
    announceCode(
      `验证码已发送至${sentModeLabel.value} ${target}，5 分钟内有效`,
    )
    codeInput.value?.focus()
  } catch (error) {
    const raw = error?.message || ''
    ElMessage.error(normalizeLoginError(error))
    if (error?.code === 428 || raw.includes('图形验证码')) {
      refreshCaptcha()
    }
  } finally {
    sending.value = false
  }
}

/* ---------------- 提交 ---------------- */
function focusFirstError() {
  nextTick(() => {
    const fields = formRef.value?.fields || []
    const first = fields.find((field) => toValue(field.validateState) === 'error')
    const el = toValue(first?.$el)
    el?.querySelector('input')?.focus()
  })
}

function onEnterKey(e) {
  if (e.isComposing || e.defaultPrevented) return
  const target = e.target
  if (target?.closest?.('button, .el-checkbox, .el-radio-button, .pwd-toggle')) return
  if (loading.value) return
  handleSubmit()
}

function normalizeLoginError(error) {
  const raw = (error?.message || '').trim()
  if (/网络异常|Failed to fetch|NetworkError/.test(raw)) {
    return '登录失败，请检查网络后重试'
  }
  if (raw.includes('超时')) return '请求超时，请稍后重试'
  if (raw.includes('HTTP') || /请求失败/.test(raw)) return '服务暂时不可用，请稍后重试'
  if (raw.includes('用户已存在')) return '用户名、邮箱或手机号已被占用，请修改后重试'
  return raw || '登录失败，请稍后重试'
}

async function handleSubmit() {
  if (loading.value || pending) return
  pending = true
  try {
    // 验证码登录的图形验证码已在「获取验证码」时校验并消费，提交时不再重复要求
    if (isCodeCredential.value) {
      await formRef.value.validateField(['account', 'code'])
    } else {
      await formRef.value.validate()
    }
  } catch {
    pending = false
    focusFirstError()
    return
  }

  loading.value = true
  try {
    const account = form.account.trim()
    // 验证码登录只提交当前选中方式的账号 + code；密码登录必须携带图形验证码
    const payload = isCodeCredential.value
      ? { [form.loginMode]: account, code: form.code.trim(), loginType: 'code' }
      : {
          [form.loginMode]: account,
          password: form.password,
          loginType: 'password',
          captchaKey: form.captchaKey,
          captchaCode: form.captchaCode.trim(),
        }
    const user = await login(payload)
    setToken(user.token, form.remember)
    setCachedUser({
      id: user.id,
      username: user.username,
      roles: user.roles || [],
      permissions: user.permissions || [],
    })
    resetCodeState()
    ElMessage.success('登录成功')
    emit('success', user)
  } catch (error) {
    const raw = error?.message || ''
    ElMessage.error(normalizeLoginError(error))
    if (error?.code === 428 || raw.includes('图形验证码')) {
      // 图形验证码错误/过期/已消费：一次性作废，刷新图片并重新输入
      refreshCaptcha()
    } else if (isCodeCredential.value) {
      if (error?.code === 401 || /验证码/.test(raw)) {
        await nextTick()
        codeInput.value?.focus()
        codeInput.value?.select()
      }
    } else if (error?.code === 401 || /账号或密码错误|密码错误/.test(raw)) {
      await nextTick()
      passwordInput.value?.focus()
      passwordInput.value?.select()
      // 密码错误时当前图形验证码已消费，自动刷新一张
      refreshCaptcha(false)
    }
  } finally {
    loading.value = false
    pending = false
  }
}

onMounted(() => {
  document.title = PAGE_TITLE
  loadCaptcha()
})

onBeforeUnmount(() => {
  stopCountdown()
  if (captchaRetryTimer) clearTimeout(captchaRetryTimer)
  document.title = BASE_TITLE
})
</script>

<template>
  <main class="auth-shell">
    <section class="auth-card auth-card--split" aria-label="登录 CloudPlatform">
      <aside class="auth-aside">
        <div class="aside-head">
          <img class="auth-logo aside-logo" src="/favicon.svg?v=20270102" alt="" aria-hidden="true" />
          <div>
            <h1 class="aside-title">CloudPlatform</h1>
            <p class="aside-sub">CLOUD MANAGEMENT</p>
          </div>
        </div>

        <p class="aside-slogan">一站式云平台<br />管理与智能助手控制台</p>

        <ul class="aside-features">
          <li class="aside-feature">
            <span class="feature-icon" aria-hidden="true">
              <el-icon :size="16"><MagicStick /></el-icon>
            </span>
            <div class="feature-text">
              <strong>AI 智能助手</strong>
              <em>流式对话，随问随答</em>
            </div>
          </li>
          <li class="aside-feature">
            <span class="feature-icon" aria-hidden="true">
              <el-icon :size="16"><TrendCharts /></el-icon>
            </span>
            <div class="feature-text">
              <strong>用量可视化</strong>
              <em>模型 Token 消耗一目了然</em>
            </div>
          </li>
        </ul>
      </aside>

      <div class="auth-main">
        <div class="auth-brand auth-brand--mobile">
          <img class="auth-logo" src="/favicon.svg?v=20270102" alt="" aria-hidden="true" />
          <div class="auth-brand-text">
            <h2 class="auth-brand-title">CloudPlatform</h2>
            <p>管理平台登录</p>
          </div>
        </div>

        <h2 class="auth-welcome">欢迎回来</h2>
        <p class="auth-welcome-sub">登录你的账号，继续云上管理之旅</p>

        <el-form
        ref="formRef"
        class="auth-form"
        :model="form"
        :rules="rules"
        :validate-on-rule-change="false"
        label-position="top"
        @keyup.enter="onEnterKey"
      >
        <div class="login-mode-switch">
          <el-radio-group
            v-model="form.loginMode"
            class="segmented"
            aria-label="登录方式"
            @change="handleModeChange"
          >
            <el-radio-button
              v-for="item in LOGIN_MODES"
              :key="item.value"
              :value="item.value"
            >
              {{ item.label }}
            </el-radio-button>
          </el-radio-group>
        </div>

        <el-form-item :label="currentMode.fieldLabel" prop="account">
          <el-input
            ref="accountInput"
            v-model="form.account"
            :prefix-icon="currentMode.icon"
            :placeholder="currentMode.placeholder"
            :autocomplete="currentMode.autocomplete"
            :inputmode="currentMode.inputmode"
            :maxlength="currentMode.maxlength"
            clearable
          />
        </el-form-item>

        <div v-if="needsCode" class="credential-switch">
          <div id="credential-label" class="auth-field-label">登录凭证</div>
          <el-radio-group
            v-model="form.credentialType"
            class="credential-group"
            aria-labelledby="credential-label"
            @change="handleCredentialChange"
          >
            <el-radio-button
              v-for="item in CREDENTIAL_TYPES"
              :key="item.value"
              :value="item.value"
            >
              {{ item.label }}
            </el-radio-button>
          </el-radio-group>
        </div>

        <el-form-item label="图形验证码" prop="captchaCode">
          <div class="code-row">
            <el-input
              ref="captchaInput"
              v-model="form.captchaCode"
              class="code-input"
              :prefix-icon="Key"
              placeholder="请输入右侧 4 位字符"
              maxlength="4"
              autocomplete="off"
              @input="handleCaptchaInput"
            />
            <button
              type="button"
              class="captcha-img-btn"
              :disabled="captchaLoading"
              :aria-label="captchaLoading ? '加载中' : '点击刷新图形验证码'"
              title="点击刷新"
              @click="loadCaptcha"
            >
              <img
                v-if="captcha.image"
                :src="captcha.image"
                alt="图形验证码，点击刷新"
                class="captcha-img"
              />
              <span v-else class="captcha-placeholder">{{
                captchaLoading ? '加载中…' : '点击获取'
              }}</span>
            </button>
          </div>
        </el-form-item>

        <el-form-item v-if="isCodeCredential" label="验证码" prop="code">
          <div class="code-row">
            <el-input
              ref="codeInput"
              v-model="form.code"
              class="code-input"
              :prefix-icon="Key"
              placeholder="请输入 6 位验证码"
              maxlength="6"
              inputmode="numeric"
              autocomplete="one-time-code"
              @input="handleCodeInput"
            />
            <el-button
              class="code-send-btn"
              :disabled="!canSendCode"
              @click="handleSendCode"
            >
              {{
                sending
                  ? '发送中…'
                  : countdown > 0
                    ? `${countdown}s 后重发`
                    : '获取验证码'
              }}
            </el-button>
          </div>
        </el-form-item>

        <div
          v-if="isCodeCredential"
          class="code-hint"
          :class="{ 'is-warn': hintState === 'stale' }"
        >
          <template v-if="hintState === 'sent'">
            <span class="hint-line"
              >验证码已发送至{{ sentModeLabel }}
              <code class="hint-code">{{ maskedAccount }}</code></span
            >
            <span class="hint-line">5 分钟内有效，请查收{{ sentChannel }}，未收到可稍后重试</span>
          </template>
          <template v-else-if="hintState === 'stale'">
            {{ staleLabel }}已变更，请重新获取验证码
          </template>
          <template v-else>
            <span class="hint-line">请先输入正确的图形验证码，再获取{{ sentChannel }}验证码</span>
            <span class="hint-line">发送后 5 分钟内有效，同一账号 60 秒内仅可获取一次</span>
          </template>
        </div>

        <el-form-item v-else label="密码" prop="password">
          <el-input
            ref="passwordInput"
            v-model="form.password"
            :prefix-icon="Lock"
            :type="pwdVisible ? 'text' : 'password'"
            placeholder="请输入密码"
            autocomplete="current-password"
          >
            <template #suffix>
              <button
                type="button"
                class="pwd-toggle"
                :aria-label="pwdVisible ? '隐藏密码' : '显示密码'"
                :aria-pressed="pwdVisible"
                @click="pwdVisible = !pwdVisible"
              >
                <el-icon :size="16">
                  <Hide v-if="pwdVisible" />
                  <View v-else />
                </el-icon>
              </button>
            </template>
          </el-input>
        </el-form-item>

        <div class="auth-form-extra">
          <el-checkbox v-model="form.remember">记住我</el-checkbox>
          <span class="auth-tip">忘记密码请联系管理员</span>
        </div>

        <el-button
          type="primary"
          class="auth-submit"
          :loading="loading"
          :aria-busy="loading ? 'true' : undefined"
          @click="handleSubmit"
        >
          {{ loading ? '登录中…' : '登录' }}
        </el-button>
      </el-form>

      <div class="auth-footer">
        <span>还没有账号？</span>
        <el-button class="auth-link" link @click="emit('go-register')">
          立即注册
        </el-button>
      </div>
      </div>
    </section>

    <p class="sr-only" aria-live="polite" aria-atomic="true">{{ liveForm }}</p>
    <p class="sr-only" aria-live="polite" aria-atomic="true">{{ liveCode }}</p>
  </main>
</template>
