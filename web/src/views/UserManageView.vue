<script setup>
import { onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Delete, Edit, Key, Plus, Refresh, Search, User } from '@element-plus/icons-vue'
import {
  createUser,
  deleteUser,
  fetchUsers,
  updatePassword,
  updateUser,
} from '../api/user'
import { createAdmin } from '../api/auth'

const emit = defineEmits(['assign'])

/* ---------------- 列表与分页（服务端分页） ---------------- */
const loading = ref(false)
const keyword = ref('')
const currentPage = ref(1)
const pageSize = ref(10)
const total = ref(0)
const users = ref([])

async function loadUsers() {
  loading.value = true
  try {
    const page = await fetchUsers({
      current: currentPage.value,
      size: pageSize.value,
      username: keyword.value.trim(),
    })
    users.value = page?.records || []
    total.value = Number(page?.total || 0)
  } catch (error) {
    ElMessage.error(error.message || '用户列表加载失败')
  } finally {
    loading.value = false
  }
}

let searchTimer
watch(keyword, () => {
  window.clearTimeout(searchTimer)
  searchTimer = window.setTimeout(() => {
    currentPage.value = 1
    loadUsers()
  }, 300)
})

watch([currentPage, pageSize], loadUsers)

onMounted(loadUsers)

/* ---------------- 新增 / 编辑弹窗 ---------------- */
const dialogVisible = ref(false)
const dialogMode = ref('create')
const dialogTitle = ref('新增用户')
const submitting = ref(false)
const formRef = ref()

const defaultForm = () => ({
  id: null,
  username: '',
  password: '',
  email: '',
  phone: '',
  avatarUrl: '',
  status: 1,
})

const form = reactive(defaultForm())

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { max: 50, message: '用户名长度不能超过 50', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { max: 100, message: '密码长度不能超过 100', trigger: 'blur' },
  ],
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { type: 'email', message: '邮箱格式不正确', trigger: ['blur', 'change'] },
    { max: 100, message: '邮箱长度不能超过 100', trigger: 'blur' },
  ],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1[3-9]\d{9}$/, message: '请输入正确的手机号', trigger: 'blur' },
  ],
}

function handleCreate() {
  Object.assign(form, defaultForm())
  dialogMode.value = 'create'
  dialogTitle.value = '新增用户'
  dialogVisible.value = true
}

function handleEdit(row) {
  Object.assign(form, defaultForm(), row)
  dialogMode.value = 'edit'
  dialogTitle.value = `编辑用户 - ${row.username}`
  dialogVisible.value = true
}

async function handleSubmit() {
  try {
    await formRef.value.validate()
  } catch {
    return
  }

  submitting.value = true
  try {
    if (dialogMode.value === 'create') {
      await createUser({
        username: form.username.trim(),
        password: form.password,
        email: form.email.trim(),
        phone: form.phone.trim(),
        avatarUrl: form.avatarUrl.trim(),
      })
      ElMessage.success('用户创建成功')
    } else {
      // 后端仅更新非 null 字段，且不支持在此修改用户名与密码
      await updateUser(form.id, {
        email: form.email.trim(),
        phone: form.phone.trim(),
        avatarUrl: form.avatarUrl.trim(),
        status: form.status,
      })
      ElMessage.success('用户信息已更新')
    }
    dialogVisible.value = false
    currentPage.value = 1
    await loadUsers()
  } catch (error) {
    ElMessage.error(error.message || '保存失败，请稍后重试')
  } finally {
    submitting.value = false
  }
}

function handleDialogClosed() {
  formRef.value?.resetFields()
  Object.assign(form, defaultForm())
}

/* ---------------- 修改密码 ---------------- */
const pwdDialogVisible = ref(false)
const pwdSubmitting = ref(false)
const pwdFormRef = ref()
const pwdForm = reactive({ id: null, username: '', password: '', confirmPassword: '' })

const pwdRules = {
  password: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 100, message: '密码长度需在 6 到 100 位之间', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value, callback) => {
        if (value !== pwdForm.password) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: ['blur', 'change'],
    },
  ],
}

function handleChangePassword(row) {
  Object.assign(pwdForm, { id: row.id, username: row.username, password: '', confirmPassword: '' })
  pwdDialogVisible.value = true
}

async function handlePasswordSubmit() {
  try {
    await pwdFormRef.value.validate()
  } catch {
    return
  }

  pwdSubmitting.value = true
  try {
    await updatePassword({ id: pwdForm.id, password: pwdForm.password })
    ElMessage.success('密码修改成功')
    pwdDialogVisible.value = false
  } catch (error) {
    ElMessage.error(error.message || '密码修改失败')
  } finally {
    pwdSubmitting.value = false
  }
}

function handlePwdDialogClosed() {
  pwdFormRef.value?.resetFields()
  Object.assign(pwdForm, { id: null, username: '', password: '', confirmPassword: '' })
}

/* ---------------- 新增管理员（绑定 ADMIN 角色） ---------------- */
const adminDialogVisible = ref(false)
const adminSubmitting = ref(false)
const adminFormRef = ref()
const adminForm = reactive({ username: '', password: '', email: '', phone: '' })
const defaultAdminForm = () => ({ username: '', password: '', email: '', phone: '' })
const adminRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { max: 50, message: '用户名长度不能超过 50', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 100, message: '密码长度需在 6 到 100 位之间', trigger: 'blur' },
  ],
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { type: 'email', message: '邮箱格式不正确', trigger: ['blur', 'change'] },
  ],
  phone: [
    { required: true, message: '请输入手机号', trigger: 'blur' },
    { pattern: /^1[3-9]\d{9}$/, message: '请输入正确的手机号', trigger: 'blur' },
  ],
}

function handleCreateAdmin() {
  Object.assign(adminForm, defaultAdminForm())
  adminDialogVisible.value = true
}

async function submitAdmin() {
  try {
    await adminFormRef.value.validate()
  } catch {
    return
  }

  adminSubmitting.value = true
  try {
    await createAdmin({
      username: adminForm.username.trim(),
      password: adminForm.password,
      email: adminForm.email.trim(),
      phone: adminForm.phone.trim(),
    })
    ElMessage.success('管理员账号创建成功，已绑定 ADMIN 角色')
    adminDialogVisible.value = false
    currentPage.value = 1
    await loadUsers()
  } catch (error) {
    ElMessage.error(error.message || '创建管理员失败')
  } finally {
    adminSubmitting.value = false
  }
}

function handleAdminDialogClosed() {
  adminFormRef.value?.resetFields()
  Object.assign(adminForm, defaultAdminForm())
}

/* ---------------- 删除 ---------------- */
async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(
      `确定删除用户「${row.username}」吗？此操作不可恢复。`,
      '删除确认',
      { type: 'warning', confirmButtonText: '确定删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }

  try {
    await deleteUser(row.id)
    ElMessage.success('删除成功')
    // 当前页只剩一条记录时回退一页，避免出现空白页
    if (users.value.length === 1 && currentPage.value > 1) {
      currentPage.value -= 1
    } else {
      await loadUsers()
    }
  } catch (error) {
    ElMessage.error(error.message || '删除失败')
  }
}
</script>

<template>
  <el-card shadow="never">
    <div class="toolbar">
      <el-input
        v-model="keyword"
        placeholder="搜索用户名"
        clearable
        :prefix-icon="Search"
        class="search-input"
      />
      <div class="toolbar-actions">
        <el-button :icon="Refresh" @click="loadUsers">刷新</el-button>
        <el-button :icon="User" @click="handleCreateAdmin">新增管理员</el-button>
        <el-button type="primary" :icon="Plus" @click="handleCreate">新增用户</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="users" border stripe style="width: 100%">
      <el-table-column prop="id" label="ID" width="70" align="center" />
      <el-table-column prop="username" label="用户名" min-width="120" show-overflow-tooltip />
      <el-table-column prop="email" label="邮箱" min-width="180" show-overflow-tooltip />
      <el-table-column prop="phone" label="手机号" min-width="130" />
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'">
            {{ row.status === 1 ? '启用' : '禁用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" min-width="170" align="center" />
      <el-table-column label="操作" width="260" align="center" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" size="small" :icon="Edit" @click="handleEdit(row)">
            编辑
          </el-button>
          <el-button link type="warning" size="small" :icon="Key" @click="handleChangePassword(row)">
            改密
          </el-button>
          <el-button link type="success" size="small" :icon="User" @click="emit('assign', row)">
            授权
          </el-button>
          <el-button link type="danger" size="small" :icon="Delete" @click="handleDelete(row)">
            删除
          </el-button>
        </template>
      </el-table-column>
      <template #empty>
        <el-empty description="暂无用户数据" />
      </template>
    </el-table>

    <div class="pagination">
      <el-pagination
        v-model:current-page="currentPage"
        v-model:page-size="pageSize"
        :page-sizes="[10, 20, 50]"
        :total="total"
        layout="total, sizes, prev, pager, next, jumper"
        background
      />
    </div>

    <!-- 新增 / 编辑 -->
    <el-dialog
      v-model="dialogVisible"
      :title="dialogTitle"
      width="480px"
      @closed="handleDialogClosed"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model="form.username"
            :disabled="dialogMode === 'edit'"
            placeholder="请输入用户名"
            maxlength="50"
          />
        </el-form-item>
        <el-form-item v-if="dialogMode === 'create'" label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            placeholder="请输入初始密码"
            maxlength="100"
          />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" placeholder="请输入邮箱" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="form.phone" placeholder="请输入手机号" maxlength="11" />
        </el-form-item>
        <el-form-item label="头像地址" prop="avatarUrl">
          <el-input v-model="form.avatarUrl" placeholder="选填，头像 URL" />
        </el-form-item>
        <el-form-item v-if="dialogMode === 'edit'" label="状态">
          <el-switch
            v-model="form.status"
            :active-value="1"
            :inactive-value="0"
            active-text="启用"
            inactive-text="禁用"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">确定</el-button>
      </template>
    </el-dialog>

    <!-- 修改密码 -->
    <el-dialog
      v-model="pwdDialogVisible"
      :title="`修改密码 - ${pwdForm.username}`"
      width="440px"
      @closed="handlePwdDialogClosed"
    >
      <el-form ref="pwdFormRef" :model="pwdForm" :rules="pwdRules" label-width="90px">
        <el-form-item label="新密码" prop="password">
          <el-input
            v-model="pwdForm.password"
            type="password"
            show-password
            placeholder="请输入新密码"
          />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input
            v-model="pwdForm.confirmPassword"
            type="password"
            show-password
            placeholder="请再次输入新密码"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="pwdSubmitting" @click="handlePasswordSubmit">
          确定
        </el-button>
      </template>
    </el-dialog>

    <!-- 新增管理员 -->
    <el-dialog
      v-model="adminDialogVisible"
      title="新增管理员（绑定 ADMIN 角色）"
      width="min(480px, 92vw)"
      @closed="handleAdminDialogClosed"
    >
      <el-form ref="adminFormRef" :model="adminForm" :rules="adminRules" label-width="80px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="adminForm.username" placeholder="请输入用户名" maxlength="50" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input v-model="adminForm.password" type="password" show-password placeholder="请输入密码" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="adminForm.email" placeholder="请输入邮箱" />
        </el-form-item>
        <el-form-item label="手机号" prop="phone">
          <el-input v-model="adminForm.phone" placeholder="请输入手机号" maxlength="11" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="adminDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="adminSubmitting" @click="submitAdmin">确定</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<style scoped>
.toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
  flex-wrap: wrap;
}

.search-input {
  width: 260px;
}

.toolbar-actions {
  display: flex;
  gap: 8px;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

@media (max-width: 768px) {
  .search-input {
    width: 100%;
  }

  .toolbar-actions {
    width: 100%;
  }

  .pagination {
    justify-content: center;
  }
}
</style>
