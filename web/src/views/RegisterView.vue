<script setup>
import {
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
  Lock,
  MagicStick,
  Message,
  Phone,
  Platform,
  TrendCharts,
  User,
  View,
} from '@element-plus/icons-vue'
import { register } from '../api/auth'

const emit = defineEmits(['success', 'go-login'])

const PAGE_TITLE = '注册 · CloudPlatform'
const BASE_TITLE = 'CloudPlatform 管理平台'

const formRef = ref()
const usernameInput = ref()
const loading = ref(false)
const pwdVisible = ref(false)
const confirmVisible = ref(false)
// 校验进行中的同步闸门：validate() 是异步的，仅靠 loading 挡不住连点
let pending = false

const form = reactive({
  username: '',
  email: '',
  phone: '',
  password: '',
  confirmPassword: '',
})

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { max: 50, message: '用户名长度不能超过 50', trigger: 'blur' },
  ],
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { type: 'email', message: '邮箱格式不正确', trigger: 'blur' },
    { max: 100, message: '邮箱长度不能超过 100', trigger: 'blur' },
  ],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1[3-9]\d{9}$/, message: '请输入正确的手机号', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 100, message: '密码长度需在 6 到 100 位之间', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== form.password) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur',
    },
  ],
}

// 密码变更后若确认密码已填写，重新校验一致性（避免改密码后仍能提交）
watch(
  () => form.password,
  () => {
    if (!form.confirmPassword) return
    formRef.value?.validateField('confirmPassword').catch(() => {})
  },
)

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

function normalizeRegisterError(error) {
  const raw = (error?.message || '').trim()
  if (/网络异常|Failed to fetch|NetworkError/.test(raw)) {
    return '注册失败，请检查网络后重试'
  }
  if (raw.includes('超时')) return '请求超时，请稍后重试'
  if (raw.includes('HTTP') || /请求失败/.test(raw)) return '服务暂时不可用，请稍后重试'
  if (raw.includes('用户已存在')) return '用户名、邮箱或手机号已被占用，请修改后重试'
  return raw || '注册失败，请稍后重试'
}

async function handleSubmit() {
  if (loading.value || pending) return
  pending = true
  try {
    await formRef.value.validate()
  } catch {
    pending = false
    focusFirstError()
    return
  }

  loading.value = true
  try {
    await register({
      username: form.username.trim(),
      email: form.email.trim(),
      phone: form.phone.trim(),
      password: form.password,
    })
    ElMessage.success('注册成功，请登录')
    emit('success')
  } catch (error) {
    ElMessage.error(normalizeRegisterError(error))
  } finally {
    loading.value = false
    pending = false
  }
}

onMounted(() => {
  document.title = PAGE_TITLE
})

onBeforeUnmount(() => {
  document.title = BASE_TITLE
})
</script>

<template>
  <main class="auth-shell">
    <section
      class="auth-card auth-card--split auth-card--register"
      aria-label="注册 CloudPlatform"
    >
      <aside class="auth-aside">
        <div class="aside-head">
          <span class="auth-logo aside-logo" aria-hidden="true">
            <el-icon :size="22"><Platform /></el-icon>
          </span>
          <div>
            <h1 class="aside-title">CloudPlatform</h1>
            <p class="aside-sub">CLOUD MANAGEMENT</p>
          </div>
        </div>

        <p class="aside-slogan">加入我们<br />开启云端管理与协作之旅</p>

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
              <el-icon :size="16"><Lock /></el-icon>
            </span>
            <div class="feature-text">
              <strong>精细权限管控</strong>
              <em>RBAC 角色 + 用户级授权</em>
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

        <div class="aside-foot" aria-hidden="true">
          <span class="aside-tag">SECURE</span>
          <span class="aside-tag">RBAC</span>
          <span class="aside-tag">AI READY</span>
        </div>
      </aside>

      <div class="auth-main">
        <div class="auth-brand auth-brand--mobile">
          <span class="auth-logo" aria-hidden="true">
            <el-icon :size="22"><Platform /></el-icon>
          </span>
          <div class="auth-brand-text">
            <h2 class="auth-brand-title">CloudPlatform</h2>
            <p>填写以下信息完成注册</p>
          </div>
        </div>

        <h2 class="auth-welcome">创建你的账号</h2>
        <p class="auth-welcome-sub">填写以下信息，几步完成注册</p>

        <el-form
        ref="formRef"
        class="auth-form auth-form--register"
        :model="form"
        :rules="rules"
        label-position="top"
        @keyup.enter="onEnterKey"
      >
        <el-form-item label="用户名" prop="username">
          <el-input
            ref="usernameInput"
            v-model="form.username"
            :prefix-icon="User"
            placeholder="请输入用户名"
            clearable
            autocomplete="username"
          />
        </el-form-item>

        <el-form-item label="邮箱" prop="email">
          <el-input
            v-model="form.email"
            :prefix-icon="Message"
            placeholder="请输入邮箱"
            clearable
            autocomplete="email"
          />
        </el-form-item>

        <el-form-item label="手机号" prop="phone">
          <el-input
            v-model="form.phone"
            :prefix-icon="Phone"
            placeholder="请输入手机号"
            clearable
            maxlength="11"
            inputmode="numeric"
            autocomplete="tel"
          />
        </el-form-item>

        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            :prefix-icon="Lock"
            :type="pwdVisible ? 'text' : 'password'"
            placeholder="请输入密码"
            autocomplete="new-password"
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
          <p class="auth-field-hint">至少 6 位，最长 100 位</p>
        </el-form-item>

        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input
            v-model="form.confirmPassword"
            :prefix-icon="Lock"
            :type="confirmVisible ? 'text' : 'password'"
            placeholder="请再次输入密码"
            autocomplete="new-password"
          >
            <template #suffix>
              <button
                type="button"
                class="pwd-toggle"
                :aria-label="confirmVisible ? '隐藏密码' : '显示密码'"
                :aria-pressed="confirmVisible"
                @click="confirmVisible = !confirmVisible"
              >
                <el-icon :size="16">
                  <Hide v-if="confirmVisible" />
                  <View v-else />
                </el-icon>
              </button>
            </template>
          </el-input>
        </el-form-item>

        <el-button
          type="primary"
          class="auth-submit"
          :loading="loading"
          :aria-busy="loading ? 'true' : undefined"
          @click="handleSubmit"
        >
          {{ loading ? '注册中…' : '注册' }}
        </el-button>
      </el-form>

      <div class="auth-footer">
        <span>已有账号？</span>
        <el-button class="auth-link" link @click="emit('go-login')">
          返回登录
        </el-button>
      </div>
      </div>
    </section>
  </main>
</template>
