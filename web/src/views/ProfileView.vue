<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  ArrowLeft,
  Cellphone,
  ChatDotRound,
  Clock,
  Document,
  EditPen,
  Key,
  Lock,
  Odometer,
  Refresh,
  TrendCharts,
  User,
  UserFilled,
} from '@element-plus/icons-vue'
import * as echarts from 'echarts/core'
import { BarChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { changePassword, getProfile, updateProfile } from '../api/profile'
import { fetchMyDailyUsage, fetchMyTodayUsage } from '../api/usage'
import { hasPermission, SENSITIVE_AUDIT_PERMISSION } from '../utils/permission'

echarts.use([BarChart, GridComponent, TooltipComponent, CanvasRenderer])

const props = defineProps({
  user: { type: Object, default: () => ({}) },
  backTarget: { type: String, default: 'ai-chat' },
})
const emit = defineEmits(['back', 'navigate', 'updated', 'logout'])

const loading = ref(false)
const savingProfile = ref(false)
const savingPassword = ref(false)
const profile = ref({})
const avatarError = ref(false)

const profileForm = reactive({ avatarUrl: '', email: '', phone: '' })
const passwordForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const profileFormRef = ref()
const passwordFormRef = ref()

// 修改资料 / 修改密码弹框
const profileDialogVisible = ref(false)
const passwordDialogVisible = ref(false)

/* ---------------- 今日 token 消耗 ---------------- */
const usageLoading = ref(false)
const TODAY_USAGE_DEFAULTS = {
  totalRequests: 0,
  usageReportedCount: 0,
  totalInputTokens: 0,
  totalOutputTokens: 0,
  totalTokens: 0,
  byModel: [],
}
const todayUsage = ref({ ...TODAY_USAGE_DEFAULTS })

/* ---------------- 近 7 日趋势 ---------------- */
const dailyLoading = ref(false)
const dailyUsage = ref([])
const WEEK_DAYS = 7

const weekTotal = computed(() =>
  dailyUsage.value.reduce((sum, item) => sum + Number(item?.totalTokens || 0), 0),
)

/** 近 7 日是否存在任何消耗（为 0 时展示空态而非全零图表） */
const hasDailyData = computed(() =>
  dailyUsage.value.some((item) => Number(item?.totalTokens || 0) > 0 || Number(item?.requests || 0) > 0),
)

/* ---------------- 角色 / 身份 ---------------- */
const isAdmin = computed(() => roles.value.includes('ADMIN'))
const roles = computed(() => {
  const list = profile.value.roles || props.user?.roles || []
  return Array.isArray(list) ? list : []
})
const activePermissions = computed(() => {
  const list = profile.value.permissions || props.user?.permissions || []
  return Array.isArray(list) ? list : []
})

const backLabel = computed(() => (props.backTarget === 'dashboard' ? '返回工作台' : '返回 AI 助手'))
const displayName = computed(() => profile.value.username || props.user?.username || '用户')
const avatarSrc = computed(() => (avatarError.value ? undefined : profile.value.avatarUrl || undefined))
const statusLabel = computed(() => (profile.value.status === 0 ? '已禁用' : '正常'))
const registrationTime = computed(() => formatTime(profile.value.createTime))

const roleLabels = computed(() =>
  roles.value.map((role) => (role === 'ADMIN' ? '管理员' : role === 'USER' ? '普通用户' : role || '用户')),
)

/** 按角色展示的快捷入口 */
const quickEntries = computed(() => {
  const entries = [{ key: 'ai-chat', label: 'AI 助手', icon: ChatDotRound, route: 'ai-chat', desc: '智能对话' }]
  if (isAdmin.value) {
    entries.push(
      { key: 'dashboard', label: '工作台', icon: Odometer, route: 'dashboard', desc: '数据看板' },
      { key: 'users', label: '管理后台', icon: User, route: 'users', desc: '用户管理' },
      { key: 'permissions', label: '权限中心', icon: Lock, route: 'permissions', desc: '角色授权' },
    )
  }
  if (hasPermission(activePermissions.value, SENSITIVE_AUDIT_PERMISSION)) {
    entries.push({ key: 'sensitive-audit', label: '使用统计', icon: Document, route: 'sensitive-audit', desc: '审计日志' })
  }
  return entries
})

/** 账户安全条目 */
const securityItems = computed(() => [
  {
    key: 'password',
    title: '登录密码',
    desc: '建议定期修改，保障账号安全',
    value: '已设置',
    ok: true,
    action: '修改密码',
    handler: openPasswordDialog,
  },
  {
    key: 'phone',
    title: '手机绑定',
    desc: profile.value.phone ? '绑定后可用于登录与验证码' : '绑定后可用手机号登录',
    value: profile.value.phone ? maskPhone(profile.value.phone) : '未绑定',
    ok: Boolean(profile.value.phone),
    action: profile.value.phone ? '修改' : '去绑定',
    handler: openProfileDialog,
  },
  {
    key: 'email',
    title: '邮箱绑定',
    desc: profile.value.email ? '用于接收通知与找回密码' : '绑定后可用于登录与找回密码',
    value: profile.value.email ? maskEmail(profile.value.email) : '未绑定',
    ok: Boolean(profile.value.email),
    action: profile.value.email ? '修改' : '去绑定',
    handler: openProfileDialog,
  },
])

const isProfileDirty = computed(
  () =>
    (profileForm.avatarUrl || '') !== (profile.value.avatarUrl || '') ||
    (profileForm.email || '') !== (profile.value.email || '') ||
    (profileForm.phone || '') !== (profile.value.phone || ''),
)

const profileRules = {
  email: [{ type: 'email', message: '请输入正确的邮箱地址', trigger: 'blur' }],
  phone: [{ pattern: /^1[3-9]\d{9}$/, message: '请输入正确的手机号', trigger: 'blur' }],
}

const passwordRules = {
  oldPassword: [{ required: true, message: '请输入当前密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 100, message: '新密码长度需在 6~100 之间', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value && value === passwordForm.oldPassword) {
          callback(new Error('新密码不能与当前密码相同'))
        } else {
          callback()
        }
      },
      trigger: 'blur',
    },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== passwordForm.newPassword) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur',
    },
  ],
}

function formatTime(value) {
  if (!value) return '-'
  const pad = (n) => String(n).padStart(2, '0')
  if (Array.isArray(value)) {
    const [year, month, day, hour = 0, minute = 0] = value
    return `${year}-${pad(month)}-${pad(day)} ${pad(hour)}:${pad(minute)}`
  }
  const date = value instanceof Date ? value : new Date(String(value).replace(' ', 'T'))
  if (Number.isNaN(date.getTime())) return String(value)
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

function todayLabel() {
  const d = new Date()
  const pad = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

function fmtNum(value) {
  return Number(value || 0).toLocaleString('zh-CN')
}

function maskPhone(phone) {
  return String(phone).replace(/^(\d{3})\d{4}(\d{4})$/, '$1****$2')
}

function maskEmail(email) {
  const [local = '', domain = ''] = String(email).split('@')
  if (!domain) return email
  return `${local.slice(0, 2)}***@${domain}`
}

/** 该模型总消耗占今日总量的百分比（总量为 0 时返回 0） */
function shareOf(item) {
  const total = Number(todayUsage.value.totalTokens || 0)
  if (total <= 0) return 0
  return Math.round((Number(item.totalTokens || 0) * 100) / total)
}

function fillProfileForm(data) {
  profileForm.avatarUrl = data?.avatarUrl || ''
  profileForm.email = data?.email || ''
  profileForm.phone = data?.phone || ''
  avatarError.value = false
  profileFormRef.value?.clearValidate()
}

async function loadProfile() {
  loading.value = true
  try {
    const data = await getProfile()
    profile.value = data || {}
    fillProfileForm(profile.value)
  } catch (error) {
    ElMessage.error(error.message || '获取个人资料失败')
  } finally {
    loading.value = false
  }
}

async function loadTodayUsage() {
  usageLoading.value = true
  try {
    const data = await fetchMyTodayUsage()
    todayUsage.value = {
      ...TODAY_USAGE_DEFAULTS,
      ...data,
      byModel: Array.isArray(data?.byModel) ? data.byModel : [],
    }
  } catch (error) {
    ElMessage.error(error.message || '获取今日消耗数据失败')
  } finally {
    usageLoading.value = false
  }
}

async function loadDailyUsage() {
  dailyLoading.value = true
  try {
    const data = await fetchMyDailyUsage(WEEK_DAYS)
    dailyUsage.value = Array.isArray(data) ? data : []
    await nextTick()
    renderTrendChart()
  } catch (error) {
    ElMessage.error(error.message || '获取消耗趋势失败')
  } finally {
    dailyLoading.value = false
  }
}

/* ---------------- 近 7 日趋势图 ---------------- */
const trendRef = ref(null)
let trendChart = null
let trendResizeObserver = null

function renderTrendChart() {
  if (!trendRef.value) return
  if (!trendChart) {
    trendChart = echarts.init(trendRef.value)
    trendResizeObserver = new ResizeObserver(() => trendChart?.resize())
    trendResizeObserver.observe(trendRef.value)
  }
  const days = dailyUsage.value
  trendChart.setOption({
    animationDuration: 450,
    grid: { top: 30, right: 10, bottom: 24, left: 48, containLabel: false },
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      backgroundColor: '#ffffff',
      borderColor: '#e4e7ed',
      textStyle: { color: '#1f2329', fontSize: 12 },
      formatter: (params) => {
        const item = days[params[0]?.dataIndex]
        if (!item) return ''
        return [
          `<div style="font-weight:600;margin-bottom:6px">${item.date}</div>`,
          `消耗 Token：${fmtNum(item.totalTokens)}`,
          `问答次数：${fmtNum(item.requests)}`,
        ].join('<br/>')
      },
    },
    xAxis: {
      type: 'category',
      data: days.map((item) => String(item?.date || '').slice(5).replace('-', '/')),
      axisLine: { lineStyle: { color: '#e4e7ed' } },
      axisTick: { show: false },
      axisLabel: { color: '#8a90a0', fontSize: 11 },
    },
    yAxis: {
      type: 'value',
      min: 0,
      minInterval: 1,
      splitLine: { lineStyle: { color: '#f0f2f5' } },
      axisLabel: {
        color: '#8a90a0',
        fontSize: 11,
        formatter: (value) => (Number.isInteger(value) ? (value >= 10000 ? `${Math.round(value / 1000)}k` : value) : ''),
      },
    },
    series: [
      {
        type: 'bar',
        barWidth: '42%',
        data: days.map((item, index) => ({
          value: Number(item?.totalTokens || 0),
          itemStyle: {
            color: index === days.length - 1 ? '#409eff' : 'rgba(64, 158, 255, 0.4)',
            borderRadius: [4, 4, 0, 0],
          },
        })),
        label: {
          show: true,
          position: 'top',
          fontSize: 10,
          color: '#8a90a0',
          formatter: (params) => (params.value > 0 ? fmtNum(params.value) : ''),
        },
      },
    ],
  })
}

/* ---------------- 弹框 ---------------- */
function openProfileDialog() {
  fillProfileForm(profile.value)
  profileDialogVisible.value = true
}

function openPasswordDialog() {
  passwordForm.oldPassword = ''
  passwordForm.newPassword = ''
  passwordForm.confirmPassword = ''
  passwordFormRef.value?.clearValidate()
  passwordDialogVisible.value = true
}

function resetProfileForm() {
  fillProfileForm(profile.value)
}

async function handleSaveProfile() {
  try {
    await profileFormRef.value.validate()
  } catch {
    return
  }
  savingProfile.value = true
  try {
    profile.value = await updateProfile({
      avatarUrl: profileForm.avatarUrl || null,
      email: profileForm.email || null,
      phone: profileForm.phone || null,
    })
    fillProfileForm(profile.value)
    emit('updated', { id: profile.value.id, username: profile.value.username, roles: profile.value.roles })
    profileDialogVisible.value = false
    ElMessage.success('个人资料已保存')
  } catch (error) {
    ElMessage.error(error.message || '保存失败')
  } finally {
    savingProfile.value = false
  }
}

async function handleChangePassword() {
  try {
    await passwordFormRef.value.validate()
  } catch {
    return
  }
  savingPassword.value = true
  try {
    await changePassword({
      oldPassword: passwordForm.oldPassword,
      newPassword: passwordForm.newPassword,
    })
    passwordForm.oldPassword = ''
    passwordForm.newPassword = ''
    passwordForm.confirmPassword = ''
    passwordDialogVisible.value = false
    ElMessage.success('密码修改成功，请妥善保管')
  } catch (error) {
    ElMessage.error(error.message || '修改密码失败')
  } finally {
    savingPassword.value = false
  }
}

onMounted(() => {
  loadProfile()
  loadTodayUsage()
  loadDailyUsage()
})

onBeforeUnmount(() => {
  trendResizeObserver?.disconnect()
  trendResizeObserver = null
  trendChart?.dispose()
  trendChart = null
})
</script>

<template>
  <div class="profile-shell">
    <header class="profile-header">
      <div class="header-left">
        <el-button text class="back-btn" :icon="ArrowLeft" @click="emit('back')">
          <span class="back-label">{{ backLabel }}</span>
        </el-button>
        <span class="header-divider" />
        <span class="header-title">个人中心</span>
      </div>
      <el-button text class="logout-btn" @click="emit('logout')">退出登录</el-button>
    </header>

    <main v-loading="loading" class="profile-main">
      <!-- 左侧主栏 -->
      <div class="main-col">
        <!-- 账户横幅：系统深蓝配色 -->
        <section class="account-card">
          <div class="account-top">
            <div class="account-identity">
              <el-avatar :size="62" :icon="UserFilled" :src="avatarSrc" class="account-avatar" @error="avatarError = true" />
              <div class="identity-body">
                <div class="identity-top">
                  <h1 class="identity-name">{{ displayName }}</h1>
                  <span v-for="role in roleLabels" :key="role" class="role-chip" :class="{ admin: isAdmin }">
                    {{ role }}
                  </span>
                  <span class="status-badge" :class="{ disabled: profile.status === 0 }">
                    <i class="status-dot" />{{ statusLabel }}
                  </span>
                </div>
                <div class="identity-sub">用户 ID：{{ profile.id ?? props.user?.id ?? '-' }} · 今天也要高效的一天 👋</div>
              </div>
            </div>

            <div class="account-actions">
              <el-button class="ghost-btn" :icon="EditPen" @click="openProfileDialog">修改资料</el-button>
              <el-button class="solid-btn" :icon="Key" @click="openPasswordDialog">修改密码</el-button>
            </div>
          </div>

          <div class="account-meta">
            <div class="meta-item">
              <span class="meta-label"><el-icon><Clock /></el-icon>注册时间</span>
              <span class="meta-value">{{ registrationTime }}</span>
            </div>
            <div class="meta-item">
              <span class="meta-label"><el-icon><Cellphone /></el-icon>手机号</span>
              <span class="meta-value">{{ profile.phone ? maskPhone(profile.phone) : '未设置' }}</span>
            </div>
            <div class="meta-item">
              <span class="meta-label"><el-icon><User /></el-icon>邮箱</span>
              <span class="meta-value meta-email" :title="profile.email ? maskEmail(profile.email) : '未设置'">{{ profile.email ? maskEmail(profile.email) : '未设置' }}</span>
            </div>
          </div>
        </section>

        <!-- Token 用量中心 -->
        <section class="panel usage-card">
          <div class="panel-head">
            <div>
              <div class="panel-title"><el-icon><TrendCharts /></el-icon>Token 用量中心</div>
              <p class="panel-desc">{{ todayLabel() }} · 当日账号 AI 对话用量统计</p>
            </div>
            <el-button text class="refresh-btn" :icon="Refresh" :loading="usageLoading || dailyLoading" @click="loadTodayUsage(); loadDailyUsage()">
              刷新
            </el-button>
          </div>

          <div class="panel-body">
            <div class="usage-kpis">
              <div class="kpi kpi-total">
                <span class="kpi-label">今日消耗总量</span>
                <span class="kpi-value">{{ fmtNum(todayUsage.totalTokens) }}</span>
                <span class="kpi-unit">tokens</span>
              </div>
              <div class="kpi">
                <span class="kpi-label">问答次数</span>
                <span class="kpi-value">{{ fmtNum(todayUsage.totalRequests) }}</span>
                <span class="kpi-unit">次</span>
              </div>
              <div class="kpi">
                <span class="kpi-label">输入 tokens</span>
                <span class="kpi-value">{{ fmtNum(todayUsage.totalInputTokens) }}</span>
              </div>
              <div class="kpi">
                <span class="kpi-label">输出 tokens</span>
                <span class="kpi-value">{{ fmtNum(todayUsage.totalOutputTokens) }}</span>
              </div>
            </div>

            <div class="trend-section">
              <div class="trend-head">
                <span class="trend-title">近 {{ WEEK_DAYS }} 日消耗趋势</span>
                <span class="trend-sum">近 {{ WEEK_DAYS }} 日合计 <b>{{ fmtNum(weekTotal) }}</b> tokens</span>
              </div>
              <div v-show="hasDailyData" ref="trendRef" class="trend-chart" />
              <div v-if="!hasDailyData" class="trend-empty">
                <el-icon :size="22"><TrendCharts /></el-icon>
                <span>近 {{ WEEK_DAYS }} 日暂无消耗记录</span>
              </div>
            </div>

            <div class="detail-section">
              <div class="trend-head">
                <span class="trend-title">模型消耗明细</span>
                <span v-if="todayUsage.byModel.length" class="trend-unit">单位：tokens</span>
              </div>

              <div v-if="todayUsage.byModel.length" class="model-list">
                <div v-for="item in todayUsage.byModel" :key="item.modelName" class="model-row">
                  <span class="model-name" :title="item.modelName">{{ item.modelName || '未知模型' }}</span>
                  <div class="model-bar-track">
                    <div class="model-bar" :style="{ width: `${shareOf(item)}%` }" />
                  </div>
                  <span class="model-num">{{ fmtNum(item.totalTokens) }}</span>
                  <span class="model-percent">{{ shareOf(item) }}%</span>
                </div>
              </div>

              <el-empty
                v-else
                description="今天还没有 AI 对话消耗，去和助手聊聊吧"
                :image-size="72"
              />
            </div>
          </div>
        </section>
      </div>

      <!-- 右侧栏 -->
      <div class="side-col">
        <!-- 快捷入口（按角色展示） -->
        <section class="panel side-panel">
          <div class="side-head">
            <span class="side-title">快捷入口</span>
          </div>
          <div class="quick-grid">
            <button
              v-for="(entry, index) in quickEntries"
              :key="entry.key"
              type="button"
              class="quick-item"
              :class="{ 'quick-item--wide': index === quickEntries.length - 1 && quickEntries.length % 2 === 1 }"
              @click="emit('navigate', entry.route)"
            >
              <span class="quick-icon"><el-icon :size="18"><component :is="entry.icon" /></el-icon></span>
              <span class="quick-text">
                <span class="quick-label">{{ entry.label }}</span>
                <span class="quick-desc">{{ entry.desc }}</span>
              </span>
            </button>
          </div>
        </section>

        <!-- 账户安全 -->
        <section class="panel side-panel">
          <div class="side-head">
            <span class="side-title">账户安全</span>
          </div>
          <div class="security-list">
            <div v-for="item in securityItems" :key="item.key" class="security-item">
              <div class="security-info">
                <div class="security-title-row">
                  <span class="security-title">{{ item.title }}</span>
                  <span class="security-status" :class="{ ok: item.ok }">{{ item.value }}</span>
                </div>
                <p class="security-desc">{{ item.desc }}</p>
              </div>
              <el-button text size="small" class="security-action" @click="item.handler">{{ item.action }}</el-button>
            </div>
          </div>
        </section>
      </div>
    </main>

    <!-- 修改资料弹框 -->
    <el-dialog v-model="profileDialogVisible" title="修改资料" width="480px" class="profile-dialog">
      <el-form ref="profileFormRef" :model="profileForm" :rules="profileRules" label-position="top">
        <el-form-item label="头像 URL" prop="avatarUrl">
          <el-input v-model="profileForm.avatarUrl" placeholder="可选，填写图片地址" clearable />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="profileForm.email" placeholder="请输入邮箱" clearable />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="profileForm.phone" placeholder="请输入手机号" clearable />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="profileDialogVisible = false">取消</el-button>
        <el-button :disabled="!isProfileDirty || savingProfile" @click="resetProfileForm">重置</el-button>
        <el-button type="primary" :loading="savingProfile" @click="handleSaveProfile">保存</el-button>
      </template>
    </el-dialog>

    <!-- 修改密码弹框 -->
    <el-dialog v-model="passwordDialogVisible" title="修改密码" width="480px" class="profile-dialog">
      <el-form ref="passwordFormRef" :model="passwordForm" :rules="passwordRules" label-position="top">
        <el-form-item label="当前密码" prop="oldPassword">
          <el-input
            v-model="passwordForm.oldPassword"
            type="password"
            show-password
            placeholder="请输入当前密码"
            autocomplete="current-password"
          />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input
            v-model="passwordForm.newPassword"
            type="password"
            show-password
            placeholder="6~100 位字符"
            autocomplete="new-password"
          />
        </el-form-item>
        <el-form-item label="确认新密码" prop="confirmPassword">
          <el-input
            v-model="passwordForm.confirmPassword"
            type="password"
            show-password
            placeholder="再次输入新密码"
            autocomplete="new-password"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="passwordDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingPassword" @click="handleChangePassword">确认修改</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.profile-shell {
  min-height: 100vh;
  background: #f0f2f5;
  color: #1f2329;
  font-family: 'Helvetica Neue', Helvetica, 'PingFang SC', 'Microsoft YaHei', Arial, sans-serif;
}

/* ---------------- 顶部栏 ---------------- */
.profile-header {
  height: 56px;
  padding: 0 24px;
  background: #ffffff;
  border-bottom: 1px solid #e4e7ed;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  position: sticky;
  top: 0;
  z-index: 10;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.back-btn {
  color: #5a6070;
  font-size: 13px;
  padding: 6px 10px;
}

.back-btn:hover {
  color: #409eff;
  background: #ecf5ff;
}

.header-divider {
  width: 1px;
  height: 16px;
  background: #e4e7ed;
}

.header-title {
  font-size: 15px;
  font-weight: 600;
  color: #1f2329;
  white-space: nowrap;
}

.logout-btn {
  color: #8a90a0;
  font-size: 13px;
}

.logout-btn:hover {
  color: #e34d59;
}

/* ---------------- 主体：左主栏 + 右侧栏 ---------------- */
.profile-main {
  max-width: 1200px;
  margin: 0 auto;
  padding: 20px 24px 44px;
  display: grid;
  grid-template-columns: minmax(0, 1fr) 300px;
  gap: 16px;
  align-items: start;
}

.main-col {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.side-col {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

/* ---------------- 账户横幅（浅冰青配色，与登录页背景同源） ---------------- */
.account-card {
  background: linear-gradient(135deg, #f5f9fa 0%, #f0f5f7 55%, #e9f1f4 100%);
  border: 1px solid #e2ecef;
  border-radius: 14px;
  padding: 24px 28px 22px;
  color: #1f2329;
  box-shadow: 0 2px 10px rgba(31, 35, 41, 0.03);
}

.account-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.account-identity {
  display: flex;
  align-items: center;
  gap: 16px;
  min-width: 0;
}

.account-actions {
  display: flex;
  gap: 10px;
  flex-shrink: 0;
}

.account-avatar {
  background: #dcefff;
  color: #409eff;
  border: 2px solid #b9dcff;
  font-size: 24px;
  flex-shrink: 0;
}

.identity-body {
  min-width: 0;
}

.identity-top {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.identity-name {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  color: #1f2329;
  line-height: 1.3;
}

.role-chip {
  font-size: 12px;
  line-height: 1;
  padding: 4px 10px;
  border-radius: 12px;
  background: #eef1f5;
  color: #4e5969;
}

.role-chip.admin {
  background: #e8f3ff;
  color: #2f7cd6;
}

.status-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  color: #52c41a;
  background: #f0faf0;
  padding: 4px 10px;
  border-radius: 12px;
}

.status-badge.disabled {
  color: #e34d59;
  background: #fdecee;
}

.status-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}

.identity-sub {
  margin-top: 7px;
  font-size: 12px;
  color: #8a90a0;
}

/* 横幅按钮 */
.account-actions :deep(.el-button) {
  border-radius: 8px;
}

.account-actions .ghost-btn {
  background: #ffffff;
  border: 1px solid #d4e2e8;
  color: #4e5969;
}

.account-actions .ghost-btn:hover {
  background: #f7fbfc;
  border-color: #a0cfff;
  color: #409eff;
}

.account-actions .solid-btn {
  background: #409eff;
  border: 1px solid #409eff;
  color: #ffffff;
}

.account-actions .solid-btn:hover {
  background: #66b1ff;
  border-color: #66b1ff;
  color: #ffffff;
}

.account-meta {
  margin-top: 20px;
  padding-top: 18px;
  border-top: 1px solid #dfe9ee;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.meta-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.meta-label {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  color: #8a90a0;
}

.meta-value {
  font-size: 14px;
  font-weight: 500;
  color: #1f2329;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ---------------- 通用面板 ---------------- */
.panel {
  background: #ffffff;
  border: 1px solid #e4e7ed;
  border-radius: 14px;
  box-shadow: 0 2px 10px rgba(31, 35, 41, 0.03);
  overflow: hidden;
}

.panel-head {
  padding: 18px 22px 14px;
  border-bottom: 1px solid #f0f2f5;
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.panel-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 600;
  color: #1f2329;
}

.panel-title .el-icon {
  color: #409eff;
  font-size: 17px;
}

.panel-desc {
  margin: 5px 0 0;
  font-size: 12px;
  color: #8a90a0;
}

.panel-body {
  padding: 18px 22px 22px;
}

.refresh-btn {
  color: #409eff;
  font-size: 13px;
}

/* ---------------- KPI ---------------- */
.usage-kpis {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.kpi {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 13px 15px;
  background: #f7f9fc;
  border: 1px solid #eef1f6;
  border-radius: 10px;
  min-width: 0;
}

.kpi-total {
  background: linear-gradient(135deg, #ecf5ff, #f4f9ff);
  border-color: #d9ecff;
}

.kpi-label {
  font-size: 12px;
  color: #8a90a0;
}

.kpi-value {
  font-size: 22px;
  font-weight: 700;
  line-height: 1.2;
  color: #1f2329;
  font-variant-numeric: tabular-nums;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.kpi-total .kpi-value {
  color: #409eff;
}

.kpi-unit {
  font-size: 12px;
  color: #8a90a0;
}

/* ---------------- 近 7 日趋势 ---------------- */
.trend-section,
.detail-section {
  margin-top: 18px;
}

.trend-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 8px;
}

.trend-title {
  font-size: 13px;
  font-weight: 600;
  color: #4e5969;
}

.trend-sum {
  font-size: 12px;
  color: #8a90a0;
}

.trend-sum b {
  color: #409eff;
  font-weight: 600;
}

.trend-unit {
  font-size: 12px;
  color: #c0c6cf;
}

.trend-chart {
  width: 100%;
  height: 210px;
}

/* 近 7 日无消耗时的轻量空态 */
.trend-empty {
  height: 150px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  border: 1px dashed #e4e7ed;
  border-radius: 10px;
  background: #fafbfc;
  color: #a0a6b2;
  font-size: 12px;
}

/* ---------------- 模型消耗明细 ---------------- */
.model-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

/* 明细空态压紧，避免占位过高 */
.model-list + :deep(.el-empty),
.detail-section :deep(.el-empty) {
  padding: 20px 0 8px;
}

.model-row {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.model-name {
  flex: 0 0 150px;
  font-size: 13px;
  font-weight: 500;
  color: #1f2329;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.model-bar-track {
  flex: 1 1 auto;
  height: 8px;
  border-radius: 4px;
  background: #f0f2f5;
  overflow: hidden;
  min-width: 60px;
}

.model-bar {
  height: 100%;
  border-radius: 4px;
  background: linear-gradient(90deg, #79bbff, #409eff);
  transition: width 300ms ease;
}

.model-num {
  flex: 0 0 auto;
  font-size: 13px;
  font-weight: 600;
  color: #1f2329;
  font-variant-numeric: tabular-nums;
}

.model-percent {
  flex: 0 0 42px;
  font-size: 12px;
  color: #8a90a0;
  text-align: right;
  font-variant-numeric: tabular-nums;
}

/* ---------------- 右侧栏 ---------------- */
.side-panel {
  border-radius: 14px;
}

.side-head {
  padding: 14px 18px 12px;
  border-bottom: 1px solid #f0f2f5;
}

.side-title {
  font-size: 14px;
  font-weight: 600;
  color: #1f2329;
}

/* 快捷入口 */
.quick-grid {
  padding: 14px;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.quick-item {
  border: 1px solid #eef1f6;
  background: #f7f9fc;
  border-radius: 10px;
  padding: 12px 10px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 5px;
  cursor: pointer;
  font: inherit;
  transition: border-color 140ms ease, transform 140ms ease, box-shadow 140ms ease;
}

.quick-item:hover {
  border-color: #a0cfff;
  background: #ecf5ff;
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(64, 158, 255, 0.14);
}

.quick-icon {
  width: 34px;
  height: 34px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #e8f3ff;
  color: #409eff;
  flex-shrink: 0;
}

.quick-text {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  min-width: 0;
}

.quick-label {
  font-size: 13px;
  font-weight: 500;
  color: #1f2329;
}

.quick-desc {
  font-size: 11px;
  color: #a0a6b2;
}

/* 奇数个入口时末项占满整行，横向排布避免孤块 */
.quick-item--wide {
  grid-column: 1 / -1;
  flex-direction: row;
  justify-content: flex-start;
  gap: 12px;
  padding: 12px 16px;
}

.quick-item--wide .quick-text {
  flex-direction: row;
  align-items: baseline;
  justify-content: flex-start;
  gap: 10px;
}

/* 账户安全 */
.security-list {
  padding: 6px 18px 12px;
}

.security-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 12px 0;
  border-bottom: 1px solid #f5f6f8;
}

.security-item:last-child {
  border-bottom: none;
}

.security-info {
  min-width: 0;
}

.security-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.security-title {
  font-size: 13px;
  font-weight: 500;
  color: #1f2329;
}

.security-status {
  font-size: 11px;
  color: #c0c6cf;
  background: #f5f6f8;
  padding: 2px 8px;
  border-radius: 10px;
}

.security-status.ok {
  color: #52c41a;
  background: #f0faf0;
}

.security-desc {
  margin: 4px 0 0;
  font-size: 11px;
  color: #a0a6b2;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.security-action {
  color: #409eff;
  font-size: 12px;
  flex-shrink: 0;
}

/* ---------------- 弹框表单 ---------------- */
.profile-dialog :deep(.el-form-item__label) {
  font-size: 13px;
  color: #4e5969;
  padding-bottom: 6px;
}

.profile-dialog :deep(.el-input__wrapper) {
  border-radius: 8px;
}

/* ---------------- 响应式 ---------------- */
@media (max-width: 1080px) {
  .profile-main {
    grid-template-columns: minmax(0, 1fr);
  }

  .side-col {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(280px, 1fr));
    align-items: start;
  }
}

@media (max-width: 640px) {
  .profile-header {
    padding: 0 14px;
  }

  .back-label {
    display: none;
  }

  .profile-main {
    padding: 14px 12px 32px;
  }

  .account-card {
    padding: 20px 16px;
  }

  .account-identity {
    gap: 12px;
  }

  .identity-name {
    font-size: 18px;
  }

  .panel-head,
  .panel-body {
    padding-left: 16px;
    padding-right: 16px;
  }

  .account-meta {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .usage-kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .model-name {
    flex-basis: 96px;
  }

  .account-actions {
    width: 100%;
  }

  .account-actions :deep(.el-button) {
    flex: 1;
    margin-left: 0;
  }
}
</style>
