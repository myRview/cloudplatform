<script setup>
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  ArrowDown,
  Document,
  Expand,
  Fold,
  UserFilled,
} from '@element-plus/icons-vue'
import AiChatView from './views/AiChatView.vue'
import DashboardView from './views/DashboardView.vue'
import LoginView from './views/LoginView.vue'
import PermissionManageView from './views/PermissionManageView.vue'
import ProfileView from './views/ProfileView.vue'
import RegisterView from './views/RegisterView.vue'
import SensitiveAuditView from './views/SensitiveAuditView.vue'
import UserManageView from './views/UserManageView.vue'
import { getCurrentUser, logout } from './api/auth'
import { clearAllAuth, getCachedUser, getToken, setCachedUser } from './utils/auth'
import { hasPermission, SENSITIVE_AUDIT_PERMISSION } from './utils/permission'

/* ---------------- 轻量 hash 路由（不引入 vue-router） ---------------- */
const ROUTES = [
  'login', 'register', 'dashboard', 'ai-chat', 'users',
  'permissions', 'sensitive-audit', 'settings', 'profile',
]
const ADMIN_ROUTES = ['dashboard', 'users', 'permissions', 'settings']
const view = ref('login')
const currentUser = ref(getCachedUser() || {})
const permissionReady = ref(false)
const collapsed = ref(false)
const isMobile = ref(false)
const assignTarget = ref(null)

const isAdmin = computed(() => (currentUser.value?.roles || []).includes('ADMIN'))
const defaultRoute = computed(() => (isAdmin.value ? 'dashboard' : 'ai-chat'))
const canViewSensitiveAudit = computed(() =>
  hasPermission(currentUser.value?.permissions, SENSITIVE_AUDIT_PERMISSION),
)

const menuItems = computed(() => [
  { index: 'dashboard', title: '仪表盘', icon: 'Odometer' },
  { index: 'ai-chat', title: 'AI 助手', icon: 'ChatDotRound' },
  { index: 'users', title: '用户管理', icon: 'User' },
  { index: 'permissions', title: '权限管理', icon: 'Lock' },
  ...(canViewSensitiveAudit.value
    ? [{ index: 'sensitive-audit', title: '敏感信息审计', icon: 'Document' }]
    : []),
  { index: 'settings', title: '系统设置', icon: 'Setting' },
])

const currentTitle = computed(() => {
  const found = menuItems.value.find((item) => item.index === view.value)
  if (found) return found.title
  return view.value === 'sensitive-audit' ? '敏感信息审计' : '个人中心'
})
const displayName = computed(() => currentUser.value?.username || '用户')

function saveCurrentUser(user) {
  const next = {
    id: user?.id,
    username: user?.username,
    roles: user?.roles || [],
    permissions: user?.permissions || [],
  }
  currentUser.value = next
  setCachedUser(next)
  permissionReady.value = true
}

function routeFromHash() {
  const hash = window.location.hash.replace(/^#\/?/, '')
  if (ROUTES.includes(hash)) return hash
  return defaultRoute.value
}

function applyRoute() {
  const target = routeFromHash()
  const loggedIn = Boolean(getToken())

  // 登录守卫：未登录只能访问登录/注册页
  if (!loggedIn && target !== 'login' && target !== 'register') {
    view.value = 'login'
    return
  }
  // 已登录访问认证页：管理员回工作台，普通用户直达 AI 助手
  if (loggedIn && (target === 'login' || target === 'register')) {
    navigate(defaultRoute.value)
    return
  }
  // 非管理员禁止进入管理后台
  if (loggedIn && !isAdmin.value && ADMIN_ROUTES.includes(target)) {
    navigate('ai-chat')
    return
  }
  // 敏感信息审计页：需具备 system:user:sensitive:view 权限（等待用户权限加载完成后再判定）
  if (target === 'sensitive-audit') {
    if (!permissionReady.value) return
    if (!canViewSensitiveAudit.value) {
      ElMessage.warning('无权查看敏感信息审计页面')
      navigate(defaultRoute.value)
      return
    }
  }
  view.value = target
}

function navigate(target) {
  const nextHash = `#/${target}`
  if (window.location.hash === nextHash) {
    applyRoute()
  } else {
    window.location.hash = nextHash
  }
}

function handleHashChange() {
  applyRoute()
}

function handleUnauthorized(event) {
  clearAllAuth()
  currentUser.value = {}
  permissionReady.value = false
  navigate('login')
  ElMessage.warning(event?.detail?.message || '登录已过期，请重新登录')
}

function syncViewport() {
  isMobile.value = window.matchMedia('(max-width: 768px)').matches
  if (isMobile.value) collapsed.value = true
}

onMounted(() => {
  window.addEventListener('hashchange', handleHashChange)
  window.addEventListener('auth:unauthorized', handleUnauthorized)
  window.addEventListener('resize', syncViewport)
  syncViewport()

  if (getToken()) {
    // 刷新页面后用 Sa-Token 恢复用户信息、角色与权限；失败交由请求层的 401 事件统一处理
    getCurrentUser()
      .then((user) => {
        saveCurrentUser(user)
      })
      .catch(() => {
        permissionReady.value = true
      })
      .finally(() => {
        applyRoute()
      })
  } else {
    permissionReady.value = true
  }
  applyRoute()
})

onUnmounted(() => {
  window.removeEventListener('hashchange', handleHashChange)
  window.removeEventListener('auth:unauthorized', handleUnauthorized)
  window.removeEventListener('resize', syncViewport)
})

/* ---------------- 登录 / 退出 ---------------- */
function handleLoginSuccess(user) {
  saveCurrentUser(user)
  navigate(defaultRoute.value)
}

async function handleLogout() {
  try {
    await logout()
  } catch {
    // 服务端退出失败也要清理本地登录态
  }
  clearAllAuth()
  currentUser.value = {}
  permissionReady.value = false
  navigate('login')
  ElMessage.success('已退出登录')
}

function handleMenuSelect(index) {
  // 从侧边栏进入权限页时不带用户，展示权限列表；从用户管理"授权"入口进入时才会预选用户
  assignTarget.value = null
  navigate(index)
}

function handleAssign(row) {
  assignTarget.value = { id: row.id, username: row.username }
  navigate('permissions')
}

function handleCommand(command) {
  if (command === 'logout') {
    handleLogout()
  } else {
    navigate(command)
  }
}
</script>

<template>
  <!-- 登录 / 注册：独立全屏页面 -->
  <LoginView
    v-if="view === 'login'"
    @success="handleLoginSuccess"
    @go-register="navigate('register')"
  />
  <RegisterView
    v-else-if="view === 'register'"
    @success="navigate('login')"
    @go-login="navigate('login')"
  />
  <AiChatView
    v-else-if="view === 'ai-chat'"
    :username="displayName"
    :is-admin="isAdmin"
    @navigate="navigate"
    @logout="handleLogout"
  />
  <ProfileView
    v-else-if="view === 'profile'"
    :user="currentUser"
    :back-target="isAdmin ? 'dashboard' : 'ai-chat'"
    @back="navigate(isAdmin ? 'dashboard' : 'ai-chat')"
    @navigate="navigate"
    @updated="saveCurrentUser"
    @logout="handleLogout"
  />

  <!-- 主框架 -->
  <el-container v-else class="layout">
    <el-aside :width="collapsed ? '64px' : '220px'" class="layout-aside">
      <div class="logo">
        <img class="logo-img" src="/favicon.svg?v=20270102" alt="" />
        <span v-show="!collapsed" class="logo-text">CloudPlatform</span>
      </div>
      <el-menu
        :default-active="view"
        :collapse="collapsed"
        background-color="#f2f6f7"
        text-color="#4e5969"
        active-text-color="#409eff"
        @select="handleMenuSelect"
      >
        <el-menu-item v-for="item in menuItems" :key="item.index" :index="item.index">
          <el-icon><component :is="item.icon" /></el-icon>
          <template #title>{{ item.title }}</template>
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="layout-header">
        <div class="header-left">
          <el-icon class="collapse-btn" :size="20" @click="collapsed = !collapsed">
            <Fold v-if="!collapsed" />
            <Expand v-else />
          </el-icon>
          <el-breadcrumb separator="/" class="breadcrumb">
            <el-breadcrumb-item>首页</el-breadcrumb-item>
            <el-breadcrumb-item>{{ currentTitle }}</el-breadcrumb-item>
          </el-breadcrumb>
        </div>
        <el-dropdown @command="handleCommand">
          <span class="user-info">
            <el-avatar :size="32" style="background-color: #409eff">
              <el-icon><UserFilled /></el-icon>
            </el-avatar>
            <span class="username">{{ displayName }}</span>
            <el-icon><ArrowDown /></el-icon>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="profile">个人中心</el-dropdown-item>
              <el-dropdown-item command="settings">系统设置</el-dropdown-item>
              <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>

      <el-main class="layout-main">
        <DashboardView v-if="view === 'dashboard'" @navigate="navigate" />
        <UserManageView
          v-else-if="view === 'users'"
          @assign="handleAssign"
          @navigate="navigate"
        />
        <PermissionManageView
          v-else-if="view === 'permissions'"
          :target-user="assignTarget"
        />
        <SensitiveAuditView
          v-else-if="view === 'sensitive-audit'"
          :current-user-id="currentUser?.id"
        />
        <el-card v-else shadow="never">
          <el-empty :description="`「${currentTitle}」模块待建设`" />
        </el-card>
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.layout {
  height: 100vh;
}

.layout-aside {
  background-color: #f2f6f7;
  border-right: 1px solid #e4e7ed;
  transition: width 0.2s ease;
  overflow: hidden;
}

.logo {
  height: 60px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: #1f2329;
  background-color: #e9f1f4;
  border-bottom: 1px solid #e4e7ed;
  flex-shrink: 0;
}

.logo-img {
  width: 28px;
  height: 28px;
  display: block;
  flex-shrink: 0;
}

.logo-text {
  font-size: 18px;
  font-weight: 600;
  white-space: nowrap;
}

.layout-aside :deep(.el-menu) {
  border-right: none;
  --el-menu-hover-bg-color: #e7f0f3;
}

.layout-aside :deep(.el-menu-item.is-active) {
  background-color: #e8f3ff;
}

.layout-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  background-color: #ffffff;
  border-bottom: 1px solid #e4e7ed;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 16px;
  min-width: 0;
}

.collapse-btn {
  cursor: pointer;
  color: #5a5e66;
  flex-shrink: 0;
}

.user-info {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  outline: none;
}

.username {
  font-size: 14px;
  color: #303133;
  max-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.layout-main {
  background-color: #f0f2f5;
  padding: 16px;
  overflow-y: auto;
}

@media (max-width: 768px) {
  .breadcrumb,
  .username {
    display: none;
  }

  .layout-main {
    padding: 12px;
  }
}
</style>
