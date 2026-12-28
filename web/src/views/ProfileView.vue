<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  ArrowLeft,
  Cellphone,
  Clock,
  EditPen,
  Key,
  Lock,
  User,
  UserFilled,
} from '@element-plus/icons-vue'
import { changePassword, getProfile, updateProfile } from '../api/profile'

const props = defineProps({
  user: { type: Object, default: () => ({}) },
  backTarget: { type: String, default: 'ai-chat' },
})
const emit = defineEmits(['back', 'updated', 'logout'])

const loading = ref(false)
const savingProfile = ref(false)
const savingPassword = ref(false)
const profile = ref({})
const avatarError = ref(false)
const permissionExpanded = ref(false)

const profileForm = reactive({ avatarUrl: '', email: '', phone: '' })
const passwordForm = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })
const profileFormRef = ref()
const passwordFormRef = ref()

const isAdmin = computed(() => (profile.value.roles || []).includes('ADMIN'))
const backLabel = computed(() => (props.backTarget === 'dashboard' ? '返回工作台' : '返回 AI 助手'))
const displayName = computed(() => profile.value.username || props.user?.username || '用户')
const avatarSrc = computed(() => (avatarError.value ? undefined : profile.value.avatarUrl || undefined))
const statusLabel = computed(() => (profile.value.status === 0 ? '已禁用' : '正常'))
const registrationTime = computed(() => formatTime(profile.value.createTime))

const isProfileDirty = computed(
  () =>
    (profileForm.avatarUrl || '') !== (profile.value.avatarUrl || '') ||
    (profileForm.email || '') !== (profile.value.email || '') ||
    (profileForm.phone || '') !== (profile.value.phone || ''),
)
const hasPasswordInput = computed(() =>
  Boolean(passwordForm.oldPassword || passwordForm.newPassword || passwordForm.confirmPassword),
)
const permissions = computed(() => profile.value.permissions || [])
const visiblePermissions = computed(() =>
  permissionExpanded.value ? permissions.value : permissions.value.slice(0, 10),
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

function resetProfileForm() {
  fillProfileForm(profile.value)
}

function resetPasswordForm() {
  passwordForm.oldPassword = ''
  passwordForm.newPassword = ''
  passwordForm.confirmPassword = ''
  passwordFormRef.value?.clearValidate()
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
    resetPasswordForm()
    ElMessage.success('密码修改成功，请妥善保管')
  } catch (error) {
    ElMessage.error(error.message || '修改密码失败')
  } finally {
    savingPassword.value = false
  }
}

onMounted(loadProfile)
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
      <!-- 账户横幅：身份信息 + 账号概览 -->
      <section class="account-card">
        <div class="account-identity">
          <el-avatar :size="68" :icon="UserFilled" :src="avatarSrc" class="account-avatar" @error="avatarError = true" />
          <div class="identity-body">
            <div class="identity-top">
              <h1 class="identity-name">{{ displayName }}</h1>
              <el-tag v-if="isAdmin" type="danger" effect="light" size="small" round>管理员</el-tag>
              <el-tag v-else type="info" effect="light" size="small" round>普通用户</el-tag>
              <span class="status-badge" :class="{ disabled: profile.status === 0 }">
                <i class="status-dot" />{{ statusLabel }}
              </span>
            </div>
            <div class="identity-sub">用户 ID：{{ profile.id ?? props.user?.id ?? '-' }}</div>
          </div>
        </div>

        <div class="account-meta">
          <div class="meta-item">
            <span class="meta-label"><el-icon><Clock /></el-icon>注册时间</span>
            <span class="meta-value">{{ registrationTime }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label"><el-icon><Cellphone /></el-icon>手机号</span>
            <span class="meta-value">{{ profile.phone || '未设置' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label"><el-icon><User /></el-icon>邮箱</span>
            <span class="meta-value meta-email" :title="profile.email || '未设置'">{{ profile.email || '未设置' }}</span>
          </div>
          <div class="meta-item">
            <span class="meta-label"><el-icon><Lock /></el-icon>权限数量</span>
            <span class="meta-value">{{ isAdmin ? '全部权限' : `${permissions.length} 项` }}</span>
          </div>
        </div>
      </section>

      <!-- 双栏内容：基本资料 / 安全与权限 -->
      <div class="profile-grid">
        <section class="panel">
          <div class="panel-head">
            <div>
              <div class="panel-title"><el-icon><EditPen /></el-icon>基本资料</div>
              <p class="panel-desc">更新头像链接、邮箱与手机号</p>
            </div>
            <el-tag v-if="isProfileDirty" size="small" type="warning" effect="plain">未保存</el-tag>
          </div>

          <el-form
            ref="profileFormRef"
            :model="profileForm"
            :rules="profileRules"
            label-position="top"
            class="panel-body"
          >
            <el-form-item label="头像 URL" prop="avatarUrl">
              <el-input v-model="profileForm.avatarUrl" placeholder="可选，填写图片地址" clearable />
            </el-form-item>
            <el-form-item label="邮箱" prop="email">
              <el-input v-model="profileForm.email" placeholder="请输入邮箱" clearable />
            </el-form-item>
            <el-form-item label="手机号" prop="phone">
              <el-input v-model="profileForm.phone" placeholder="请输入手机号" clearable />
            </el-form-item>

            <div class="form-actions">
              <el-button :disabled="!isProfileDirty || savingProfile" @click="resetProfileForm">重置</el-button>
              <el-button type="primary" :loading="savingProfile" @click="handleSaveProfile">保存资料</el-button>
            </div>
          </el-form>
        </section>

        <section class="panel">
          <div class="panel-head">
            <div>
              <div class="panel-title"><el-icon><Key /></el-icon>安全设置</div>
              <p class="panel-desc">定期更换密码，保障账号安全</p>
            </div>
          </div>

          <div class="panel-body">
            <el-form
              ref="passwordFormRef"
              :model="passwordForm"
              :rules="passwordRules"
              label-position="top"
            >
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
              <div class="form-actions">
                <el-button :disabled="!hasPasswordInput || savingPassword" @click="resetPasswordForm">清空</el-button>
                <el-button type="primary" :loading="savingPassword" @click="handleChangePassword">修改密码</el-button>
              </div>
            </el-form>

            <el-divider class="panel-divider" />

            <div class="permission-block">
              <div class="panel-title panel-title-sm"><el-icon><Lock /></el-icon>我的权限</div>
              <el-alert
                v-if="isAdmin"
                title="当前账号为管理员，拥有系统全部权限，可访问管理后台与 AI 助手。"
                type="success"
                :closable="false"
                show-icon
              />
              <template v-else>
                <div v-if="permissions.length" class="permission-tags">
                  <el-tag v-for="code in visiblePermissions" :key="code" size="small" type="info" effect="plain">
                    {{ code }}
                  </el-tag>
                </div>
                <p v-else class="permission-empty">暂无单独配置的权限</p>
                <button
                  v-if="permissions.length > 10"
                  type="button"
                  class="permission-toggle"
                  @click="permissionExpanded = !permissionExpanded"
                >
                  {{ permissionExpanded ? '收起' : `展开全部 ${permissions.length} 项` }}
                </button>
              </template>
            </div>
          </div>
        </section>
      </div>
    </main>
  </div>
</template>

<style scoped>
.profile-shell {
  min-height: 100vh;
  background: #f8f9fb;
  color: #1f2329;
  font-family: 'Helvetica Neue', Helvetica, 'PingFang SC', 'Microsoft YaHei', Arial, sans-serif;
}

/* ---------------- 顶部栏 ---------------- */
.profile-header {
  height: 56px;
  padding: 0 24px;
  background: #ffffff;
  border-bottom: 1px solid #eef0f4;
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
  color: #4d6bfe;
  background: #eef1ff;
}

.header-divider {
  width: 1px;
  height: 16px;
  background: #e5e8ef;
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

/* ---------------- 主体容器 ---------------- */
.profile-main {
  max-width: 1080px;
  margin: 0 auto;
  padding: 28px 24px 48px;
}

/* ---------------- 账户横幅 ---------------- */
.account-card {
  background: #ffffff;
  border: 1px solid #eef0f4;
  border-radius: 16px;
  padding: 24px 28px;
  margin-bottom: 20px;
  box-shadow: 0 2px 12px rgba(31, 35, 41, 0.03);
}

.account-identity {
  display: flex;
  align-items: center;
  gap: 18px;
  min-width: 0;
}

.account-avatar {
  background: linear-gradient(135deg, #4d6bfe, #7c94ff);
  font-size: 26px;
  flex-shrink: 0;
}

.identity-body {
  min-width: 0;
}

.identity-top {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.identity-name {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  color: #1f2329;
  line-height: 1.3;
}

.status-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 12px;
  color: #1f9d55;
  background: #eaf8f0;
  padding: 2px 9px;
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

.account-meta {
  margin-top: 22px;
  padding-top: 20px;
  border-top: 1px solid #f0f2f5;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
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

/* ---------------- 双栏面板 ---------------- */
.profile-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 20px;
  align-items: start;
}

.panel {
  background: #ffffff;
  border: 1px solid #eef0f4;
  border-radius: 16px;
  box-shadow: 0 2px 12px rgba(31, 35, 41, 0.03);
  overflow: hidden;
}

.panel-head {
  padding: 20px 24px 16px;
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
  color: #4d6bfe;
  font-size: 17px;
}

.panel-title-sm {
  font-size: 14px;
  margin-bottom: 14px;
}

.panel-desc {
  margin: 5px 0 0;
  font-size: 12px;
  color: #8a90a0;
}

.panel-body {
  padding: 20px 24px 24px;
}

.form-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 4px;
}

.panel-divider {
  margin: 6px 0 20px;
}

.permission-block {
  min-height: 88px;
}

.permission-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.permission-tags :deep(.el-tag) {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
}

.permission-empty {
  margin: 0;
  font-size: 13px;
  color: #8a90a0;
}

.permission-toggle {
  margin-top: 12px;
  padding: 0;
  border: none;
  background: transparent;
  color: #4d6bfe;
  font-size: 12px;
  cursor: pointer;
}

.permission-toggle:hover {
  text-decoration: underline;
}

/* ---------------- 表单细节 ---------------- */
.panel :deep(.el-form-item__label) {
  font-size: 13px;
  color: #4e5969;
  padding-bottom: 6px;
}

.panel :deep(.el-form-item) {
  margin-bottom: 18px;
}

.panel :deep(.el-input__wrapper) {
  border-radius: 8px;
}

.panel :deep(.el-button) {
  border-radius: 8px;
}

.panel :deep(.el-alert) {
  border-radius: 8px;
}

/* ---------------- 响应式 ---------------- */
@media (max-width: 960px) {
  .profile-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .account-meta {
    grid-template-columns: repeat(2, minmax(0, 1fr));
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
    padding: 16px 12px 36px;
  }

  .account-card {
    padding: 20px 16px;
    border-radius: 12px;
  }

  .account-identity {
    gap: 12px;
  }

  .identity-name {
    font-size: 18px;
  }

  .panel {
    border-radius: 12px;
  }

  .panel-head,
  .panel-body {
    padding-left: 16px;
    padding-right: 16px;
  }

  .form-actions :deep(.el-button) {
    flex: 1;
    margin-left: 0;
  }
}
</style>
