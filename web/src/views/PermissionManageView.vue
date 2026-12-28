<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Delete,
  Edit,
  InfoFilled,
  Key,
  Lock,
  Plus,
  Refresh,
  Search,
  Setting,
  User,
  UserFilled,
} from '@element-plus/icons-vue'
import { fetchUsers } from '../api/user'
import {
  assignPermissions,
  assignRolePermissions,
  assignUserRoles,
  clearUserPermissions,
  clearUserRoles,
  createPermission,
  createRole,
  deletePermission,
  deleteRole,
  fetchAllPermissions,
  fetchAllRoles,
  fetchPermissions,
  fetchRolePermissions,
  fetchRoles,
  fetchUserPermissions,
  fetchUserRoles,
  revokePermission,
  updatePermission,
  updateRole,
} from '../api/permission'

const props = defineProps({
  /** 从用户管理页"授权"入口跳转时带入的用户 { id, username } */
  targetUser: { type: Object, default: null },
})

const activeTab = ref('permissions')
const BUILT_IN_ROLE_CODES = ['ADMIN', 'USER']
const isBuiltInRole = (row) => BUILT_IN_ROLE_CODES.includes(row.code)

const typeOptions = [
  { value: 1, label: '菜单', tag: 'primary' },
  { value: 2, label: '按钮', tag: 'warning' },
  { value: 3, label: '接口', tag: 'info' },
]
const typeMeta = (type) => typeOptions.find((item) => item.value === type) || { label: '未知', tag: 'info' }

/* ================= Tab 1：权限列表 ================= */
const loading = ref(false)
const keyword = ref('')
const typeFilter = ref(null)
const currentPage = ref(1)
const pageSize = ref(10)
const total = ref(0)
const permissions = ref([])
const allPermissions = ref([])
const parentMap = computed(() => Object.fromEntries(allPermissions.value.map((p) => [p.id, p.name])))

async function loadPermissions() {
  loading.value = true
  try {
    const page = await fetchPermissions({
      current: currentPage.value,
      size: pageSize.value,
      keyword: keyword.value.trim(),
      type: typeFilter.value,
    })
    permissions.value = page?.records || []
    total.value = Number(page?.total || 0)
  } catch (error) {
    ElMessage.error(error.message || '权限列表加载失败')
  } finally {
    loading.value = false
  }
}

async function loadAllPermissions() {
  try {
    allPermissions.value = (await fetchAllPermissions()) || []
  } catch {
    allPermissions.value = []
  }
}

let searchTimer
watch(keyword, () => {
  window.clearTimeout(searchTimer)
  searchTimer = window.setTimeout(() => {
    currentPage.value = 1
    loadPermissions()
  }, 300)
})
watch([currentPage, pageSize, typeFilter], loadPermissions)

/* 权限新增 / 编辑 */
const dialogVisible = ref(false)
const dialogMode = ref('create')
const submitting = ref(false)
const formRef = ref()

const defaultForm = () => ({
  id: null,
  name: '',
  code: '',
  type: 3,
  parentId: 0,
  path: '',
  description: '',
  status: 1,
})
const form = reactive(defaultForm())

const rules = {
  name: [
    { required: true, message: '请输入权限名称', trigger: 'blur' },
    { max: 64, message: '权限名称长度不能超过 64', trigger: 'blur' },
  ],
  code: [
    { required: true, message: '请输入权限标识', trigger: 'blur' },
    { max: 128, message: '权限标识长度不能超过 128', trigger: 'blur' },
  ],
}

const parentOptions = computed(() => [
  { value: 0, label: '顶级权限' },
  ...allPermissions.value
    .filter((p) => p.id !== form.id)
    .map((p) => ({ value: p.id, label: `${p.name}（${p.code}）` })),
])

function handleCreate() {
  Object.assign(form, defaultForm())
  dialogMode.value = 'create'
  dialogVisible.value = true
}

function handleEdit(row) {
  Object.assign(form, defaultForm(), row, { parentId: row.parentId ?? 0 })
  dialogMode.value = 'edit'
  dialogVisible.value = true
}

async function submitPermission() {
  try {
    await formRef.value.validate()
  } catch {
    return
  }

  submitting.value = true
  const payload = {
    name: form.name.trim(),
    code: form.code.trim(),
    type: form.type,
    parentId: form.parentId,
    path: form.path?.trim() || null,
    description: form.description?.trim() || null,
    status: form.status,
  }

  try {
    if (dialogMode.value === 'create') {
      await createPermission(payload)
      ElMessage.success('权限创建成功')
    } else {
      await updatePermission(form.id, payload)
      ElMessage.success('权限已更新')
    }
    dialogVisible.value = false
    await Promise.all([loadAllPermissions(), loadPermissions()])
    if (selectedUserId.value) loadUserAccess()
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

async function handleDeletePermission(row) {
  try {
    await ElMessageBox.confirm(
      `确定删除权限「${row.name}」吗？角色与用户对该权限的关联也会被移除。`,
      '删除确认',
      { type: 'warning', confirmButtonText: '确定删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }

  try {
    await deletePermission(row.id)
    ElMessage.success('删除成功')
    if (permissions.value.length === 1 && currentPage.value > 1) {
      currentPage.value -= 1
    } else {
      await Promise.all([loadAllPermissions(), loadPermissions()])
    }
    if (selectedUserId.value) loadUserAccess()
  } catch (error) {
    ElMessage.error(error.message || '删除失败')
  }
}

/* ================= Tab 2：角色管理 ================= */
const roleLoading = ref(false)
const roleKeyword = ref('')
const rolePage = ref(1)
const roleSize = ref(10)
const roleTotal = ref(0)
const roles = ref([])
const allRoles = ref([])

async function loadRoles() {
  roleLoading.value = true
  try {
    const page = await fetchRoles({ current: rolePage.value, size: roleSize.value, keyword: roleKeyword.value.trim() })
    roles.value = page?.records || []
    roleTotal.value = Number(page?.total || 0)
  } catch (error) {
    ElMessage.error(error.message || '角色列表加载失败')
  } finally {
    roleLoading.value = false
  }
}

async function loadAllRoles() {
  try {
    allRoles.value = (await fetchAllRoles()) || []
  } catch {
    allRoles.value = []
  }
}

let roleSearchTimer
watch(roleKeyword, () => {
  window.clearTimeout(roleSearchTimer)
  roleSearchTimer = window.setTimeout(() => {
    rolePage.value = 1
    loadRoles()
  }, 300)
})
watch([rolePage, roleSize], loadRoles)

const roleDialogVisible = ref(false)
const roleMode = ref('create')
const roleSubmitting = ref(false)
const roleFormRef = ref()
const defaultRoleForm = () => ({ id: null, name: '', code: '', description: '', status: 1 })
const roleForm = reactive(defaultRoleForm())
const roleRules = {
  name: [{ required: true, message: '请输入角色名称', trigger: 'blur' }],
  code: [{ required: true, message: '请输入角色标识', trigger: 'blur' }],
}

function handleRoleCreate() {
  Object.assign(roleForm, defaultRoleForm())
  roleMode.value = 'create'
  roleDialogVisible.value = true
}

function handleRoleEdit(row) {
  Object.assign(roleForm, defaultRoleForm(), row)
  roleMode.value = 'edit'
  roleDialogVisible.value = true
}

async function submitRole() {
  try {
    await roleFormRef.value.validate()
  } catch {
    return
  }

  roleSubmitting.value = true
  const payload = {
    name: roleForm.name.trim(),
    description: roleForm.description?.trim() || null,
    status: roleForm.status,
  }
  if (roleMode.value === 'create') payload.code = roleForm.code.trim().toUpperCase()

  try {
    if (roleMode.value === 'create') {
      await createRole(payload)
      ElMessage.success('角色创建成功')
    } else {
      await updateRole(roleForm.id, payload)
      ElMessage.success('角色已更新')
    }
    roleDialogVisible.value = false
    await Promise.all([loadAllRoles(), loadRoles()])
    if (selectedUserId.value) loadUserAccess()
  } catch (error) {
    ElMessage.error(error.message || '保存失败，请稍后重试')
  } finally {
    roleSubmitting.value = false
  }
}

function handleRoleDialogClosed() {
  roleFormRef.value?.resetFields()
  Object.assign(roleForm, defaultRoleForm())
}

async function handleDeleteRole(row) {
  if (isBuiltInRole(row)) {
    ElMessage.warning('ADMIN / USER 为系统内置角色，不可删除')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确定删除角色「${row.name}」吗？该角色的用户关联与权限配置会被清理。`,
      '删除确认',
      { type: 'warning', confirmButtonText: '确定删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await deleteRole(row.id)
    ElMessage.success('删除成功')
    if (roles.value.length === 1 && rolePage.value > 1) {
      rolePage.value -= 1
    } else {
      await Promise.all([loadAllRoles(), loadRoles()])
    }
    if (selectedUserId.value) loadUserAccess()
  } catch (error) {
    ElMessage.error(error.message || '删除失败')
  }
}

/* 角色权限配置 */
const rolePermVisible = ref(false)
const rolePermRole = ref(null)
const rolePermChecked = ref([])
const rolePermLoading = ref(false)
const rolePermSubmitting = ref(false)
const permTransferData = computed(() =>
  allPermissions.value.map((p) => ({
    key: p.id,
    label: p.name,
    desc: p.code,
    type: p.type,
    disabled: p.status !== 1,
  })),
)

function filterTransferOption(query, item) {
  const kw = String(query || '').trim().toLowerCase()
  return !kw || [item.label, item.desc].some((field) => String(field || '').toLowerCase().includes(kw))
}

async function openRolePermissions(row) {
  rolePermRole.value = row
  rolePermVisible.value = true
  rolePermLoading.value = true
  try {
    const list = await fetchRolePermissions(row.id)
    rolePermChecked.value = (list || []).map((p) => p.id)
  } catch (error) {
    ElMessage.error(error.message || '角色权限加载失败')
    rolePermChecked.value = []
  } finally {
    rolePermLoading.value = false
  }
}

async function submitRolePermissions() {
  rolePermSubmitting.value = true
  try {
    await assignRolePermissions(rolePermRole.value.id, rolePermChecked.value)
    ElMessage.success('角色权限配置成功')
    rolePermVisible.value = false
    if (selectedUserId.value) loadUserAccess()
  } catch (error) {
    ElMessage.error(error.message || '配置失败')
  } finally {
    rolePermSubmitting.value = false
  }
}

/* ================= Tab 3：用户授权 ================= */
const selectedUserId = ref(null)
const userOptions = ref([])
const userLoading = ref(false)
const accessLoading = ref(false)
const userRoles = ref([])
const effectivePermissions = ref([])
const directPermissions = ref([])
const isAdminUser = computed(() => userRoles.value.some((r) => r.code === 'ADMIN'))
const selectedUser = computed(() => userOptions.value.find((u) => u.id === selectedUserId.value) || null)
const effectiveKeyword = ref('')
const effectiveTypeFilter = ref(null)
const directPermissionIds = computed(() => new Set(directPermissions.value.map((p) => p.id)))
const filteredEffectivePermissions = computed(() => {
  const kw = effectiveKeyword.value.trim().toLowerCase()
  return effectivePermissions.value.filter((p) => {
    if (effectiveTypeFilter.value && p.type !== effectiveTypeFilter.value) return false
    if (!kw) return true
    return [p.name, p.code, p.path, p.description]
      .some((field) => String(field || '').toLowerCase().includes(kw))
  })
})

function permissionSource(row) {
  return directPermissionIds.value.has(row.id) ? '额外授权' : '角色继承'
}

async function loadUserAccess() {
  if (!selectedUserId.value) {
    userRoles.value = []
    effectivePermissions.value = []
    directPermissions.value = []
    return
  }

  accessLoading.value = true
  try {
    const [grantedRoles, effective] = await Promise.all([
      fetchUserRoles(selectedUserId.value),
      fetchUserPermissions(selectedUserId.value),
    ])
    userRoles.value = grantedRoles || []
    effectivePermissions.value = effective || []

    // /user-permissions/{userId} 返回角色权限 ∪ 用户级权限，减去角色来源即为额外授权
    if (isAdminUser.value) {
      directPermissions.value = []
    } else {
      const rolePermissionLists = await Promise.all(
        userRoles.value.map((r) => fetchRolePermissions(r.id)),
      )
      const fromRole = new Set(rolePermissionLists.flat().map((p) => p.id))
      directPermissions.value = effectivePermissions.value.filter((p) => !fromRole.has(p.id))
    }
  } catch (error) {
    ElMessage.error(error.message || '用户权限信息加载失败')
    userRoles.value = []
    effectivePermissions.value = []
    directPermissions.value = []
  } finally {
    accessLoading.value = false
  }
}

let userTimer
function remoteUserSearch(query) {
  window.clearTimeout(userTimer)
  if (!query) {
    userOptions.value = []
    return
  }
  userTimer = window.setTimeout(async () => {
    userLoading.value = true
    try {
      const page = await fetchUsers({ current: 1, size: 20, username: query })
      userOptions.value = (page?.records || []).map((u) => ({
        id: u.id,
        username: u.username,
        email: u.email,
        status: u.status,
      }))
    } catch {
      userOptions.value = []
    } finally {
      userLoading.value = false
    }
  }, 250)
}

watch(selectedUserId, loadUserAccess)

// 从用户管理页跳转过来时自动切到授权页并选中该用户
watch(
  () => props.targetUser,
  (user) => {
    if (user) {
      activeTab.value = 'users'
      userOptions.value = [user]
      selectedUserId.value = user.id
    } else {
      activeTab.value = 'permissions'
    }
  },
  { immediate: true },
)

const roleAssignVisible = ref(false)
const roleAssignChecked = ref([])
const roleAssignSubmitting = ref(false)
const roleTransferData = computed(() =>
  allRoles.value.map((r) => ({
    key: r.id,
    label: r.name,
    desc: r.code,
    status: r.status,
    disabled: r.status !== 1,
  })),
)
const targetUserName = computed(() => selectedUser.value?.username || '未选择用户')
const roleTransferTitles = computed(() => ['全部角色', `已分配 ${roleAssignChecked.value.length}`])
const directPermTransferTitles = computed(() => ['全部权限', `额外权限 ${directPermChecked.value.length}`])

function openRoleAssign() {
  if (!selectedUserId.value) {
    ElMessage.warning('请先选择用户')
    return
  }
  roleAssignChecked.value = userRoles.value.map((r) => r.id)
  roleAssignVisible.value = true
}

async function submitRoleAssign() {
  roleAssignSubmitting.value = true
  try {
    await assignUserRoles(selectedUserId.value, roleAssignChecked.value)
    ElMessage.success('角色分配成功')
    roleAssignVisible.value = false
    await loadUserAccess()
  } catch (error) {
    ElMessage.error(error.message || '角色分配失败')
  } finally {
    roleAssignSubmitting.value = false
  }
}

async function handleClearRoles() {
  if (!selectedUserId.value) return ElMessage.warning('请先选择用户')
  try {
    await ElMessageBox.confirm('确定清空该用户的全部角色吗？', '清空确认', {
      type: 'warning', confirmButtonText: '确定清空', cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await clearUserRoles(selectedUserId.value)
    ElMessage.success('已清空用户角色')
    await loadUserAccess()
  } catch (error) {
    ElMessage.error(error.message || '清空失败')
  }
}

const directPermVisible = ref(false)
const directPermChecked = ref([])
const directPermSubmitting = ref(false)

function openDirectPermissions() {
  if (!selectedUserId.value) return ElMessage.warning('请先选择用户')
  if (isAdminUser.value) return ElMessage.info('管理员默认拥有全部权限，无需额外授权')
  directPermChecked.value = directPermissions.value.map((p) => p.id)
  directPermVisible.value = true
}

async function submitDirectPermissions() {
  directPermSubmitting.value = true
  try {
    await assignPermissions(selectedUserId.value, directPermChecked.value)
    ElMessage.success('用户级权限分配成功')
    directPermVisible.value = false
    await loadUserAccess()
  } catch (error) {
    ElMessage.error(error.message || '权限分配失败')
  } finally {
    directPermSubmitting.value = false
  }
}

async function handleRevokeDirect(row) {
  try {
    await revokePermission(selectedUserId.value, row.id)
    ElMessage.success(`已撤销权限「${row.name}」`)
    await loadUserAccess()
  } catch (error) {
    ElMessage.error(error.message || '撤销失败')
  }
}

async function handleClearDirect() {
  if (!selectedUserId.value) return ElMessage.warning('请先选择用户')
  try {
    await ElMessageBox.confirm('确定清空该用户的全部用户级权限吗？', '清空确认', {
      type: 'warning', confirmButtonText: '确定清空', cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await clearUserPermissions(selectedUserId.value)
    ElMessage.success('已清空用户级权限')
    await loadUserAccess()
  } catch (error) {
    ElMessage.error(error.message || '清空失败')
  }
}

onMounted(() => {
  loadAllPermissions()
  loadAllRoles()
  loadPermissions()
  loadRoles()
})
</script>

<template>
  <div>
    <el-tabs v-model="activeTab" type="card">
      <!-- Tab 1：权限列表 -->
      <el-tab-pane label="权限列表" name="permissions">
        <el-card shadow="never">
          <div class="toolbar">
            <el-input
              v-model="keyword"
              placeholder="搜索权限名称 / 标识"
              clearable
              :prefix-icon="Search"
              class="search-input"
            />
            <el-select v-model="typeFilter" placeholder="全部类型" clearable class="type-select">
              <el-option
                v-for="item in typeOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
            <div class="toolbar-actions">
              <el-button :icon="Refresh" @click="loadPermissions">刷新</el-button>
              <el-button type="primary" :icon="Plus" @click="handleCreate">新增权限</el-button>
            </div>
          </div>

          <el-table v-loading="loading" :data="permissions" border stripe style="width: 100%">
            <el-table-column prop="id" label="ID" width="70" align="center" />
            <el-table-column prop="name" label="权限名称" min-width="120" show-overflow-tooltip />
            <el-table-column prop="code" label="权限标识" min-width="170" show-overflow-tooltip />
            <el-table-column label="类型" width="90" align="center">
              <template #default="{ row }">
                <el-tag :type="typeMeta(row.type).tag" size="small">{{ typeMeta(row.type).label }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="父级" min-width="120" show-overflow-tooltip>
              <template #default="{ row }">
                {{ row.parentId ? parentMap[row.parentId] || `#${row.parentId}` : '顶级' }}
              </template>
            </el-table-column>
            <el-table-column prop="path" label="路径" min-width="140" show-overflow-tooltip />
            <el-table-column label="状态" width="90" align="center">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
                  {{ row.status === 1 ? '启用' : '禁用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createTime" label="创建时间" min-width="165" align="center" />
            <el-table-column label="操作" width="130" align="center" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" :icon="Edit" @click="handleEdit(row)">编辑</el-button>
                <el-button link type="danger" size="small" :icon="Delete" @click="handleDeletePermission(row)">删除</el-button>
              </template>
            </el-table-column>
            <template #empty><el-empty description="暂无权限数据" /></template>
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
        </el-card>
      </el-tab-pane>

      <!-- Tab 2：角色管理 -->
      <el-tab-pane label="角色管理" name="roles">
        <el-card shadow="never">
          <div class="toolbar">
            <el-input
              v-model="roleKeyword"
              placeholder="搜索角色名称 / 标识"
              clearable
              :prefix-icon="Search"
              class="search-input"
            />
            <div class="toolbar-actions">
              <el-button :icon="Refresh" @click="loadRoles">刷新</el-button>
              <el-button type="primary" :icon="Plus" @click="handleRoleCreate">新增角色</el-button>
            </div>
          </div>

          <el-table v-loading="roleLoading" :data="roles" border stripe style="width: 100%">
            <el-table-column prop="id" label="ID" width="70" align="center" />
            <el-table-column prop="name" label="角色名称" min-width="120" />
            <el-table-column prop="code" label="角色标识" min-width="120">
              <template #default="{ row }">
                <el-tag v-if="isBuiltInRole(row)" type="warning" size="small">{{ row.code }}</el-tag>
                <span v-else>{{ row.code }}</span>
              </template>
            </el-table-column>
            <el-table-column prop="description" label="描述" min-width="200" show-overflow-tooltip />
            <el-table-column label="状态" width="90" align="center">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
                  {{ row.status === 1 ? '启用' : '禁用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createTime" label="创建时间" min-width="165" align="center" />
            <el-table-column label="操作" width="220" align="center" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" :icon="Key" @click="openRolePermissions(row)">
                  配置权限
                </el-button>
                <el-button link type="primary" size="small" :icon="Edit" @click="handleRoleEdit(row)">编辑</el-button>
                <el-button
                  link
                  type="danger"
                  size="small"
                  :icon="Delete"
                  :disabled="isBuiltInRole(row)"
                  @click="handleDeleteRole(row)"
                >
                  删除
                </el-button>
              </template>
            </el-table-column>
            <template #empty><el-empty description="暂无角色数据" /></template>
          </el-table>

          <div class="pagination">
            <el-pagination
              v-model:current-page="rolePage"
              v-model:page-size="roleSize"
              :page-sizes="[10, 20, 50]"
              :total="roleTotal"
              layout="total, sizes, prev, pager, next, jumper"
              background
            />
          </div>
        </el-card>
      </el-tab-pane>

      <!-- Tab 3：用户授权 -->
      <el-tab-pane label="用户授权" name="users">
        <div v-loading="accessLoading" class="grant-layout">
          <!-- 授权对象 -->
          <section class="grant-hero">
            <div class="grant-hero-main">
              <div class="grant-field-label">授权对象</div>
              <el-select
                v-model="selectedUserId"
                filterable
                remote
                clearable
                reserve-keyword
                placeholder="输入用户名搜索并选择"
                :remote-method="remoteUserSearch"
                :loading="userLoading"
                class="user-select"
              >
                <el-option
                  v-for="user in userOptions"
                  :key="user.id"
                  :label="`${user.username}（${user.email || '无邮箱'}）`"
                  :value="user.id"
                >
                  <div class="user-option">
                    <span class="user-option-name">{{ user.username }}</span>
                    <span class="user-option-email">{{ user.email || '无邮箱' }}</span>
                  </div>
                </el-option>
              </el-select>

              <div v-if="selectedUser" class="selected-user">
                <el-avatar :size="34" :icon="UserFilled" class="selected-avatar" />
                <div class="selected-user-text">
                  <div class="selected-user-name">
                    {{ selectedUser.username }}
                    <el-tag v-if="isAdminUser" type="danger" size="small" effect="light">管理员</el-tag>
                    <el-tag v-if="selectedUser.status === 0" type="info" size="small" effect="light">已禁用</el-tag>
                  </div>
                  <div class="selected-user-sub">
                    ID {{ selectedUser.id }}<span class="dot">·</span>{{ selectedUser.email || '未设置邮箱' }}
                  </div>
                </div>
              </div>
            </div>

            <div class="grant-hero-actions">
              <el-button type="primary" :icon="User" @click="openRoleAssign">分配角色</el-button>
              <el-button :icon="Setting" @click="openDirectPermissions">额外授权</el-button>
            </div>
          </section>

          <el-alert
            v-if="isAdminUser"
            type="success"
            :closable="false"
            show-icon
            title="该用户拥有 ADMIN 角色，默认拥有系统全部权限，无需单独配置权限"
            class="grant-alert"
          />

          <div v-if="!selectedUserId" class="grant-blank">
            <el-empty description="请先在上方搜索并选择需要授权的用户" :image-size="90" />
          </div>

          <template v-else>
            <!-- 角色与额外权限概览 -->
            <div class="grant-overview">
              <section class="grant-panel">
                <div class="panel-head">
                  <div class="panel-title">
                    <el-icon><User /></el-icon>用户角色<span class="panel-count">{{ userRoles.length }}</span>
                  </div>
                  <el-button
                    v-if="userRoles.length"
                    link
                    type="danger"
                    size="small"
                    :icon="Delete"
                    @click="handleClearRoles"
                  >
                    清空
                  </el-button>
                </div>
                <div class="panel-body">
                  <div v-if="userRoles.length" class="role-list">
                    <div v-for="role in userRoles" :key="role.id" class="role-item">
                      <div class="role-icon"><el-icon><UserFilled /></el-icon></div>
                      <div class="role-info">
                        <div class="role-name">{{ role.name }}</div>
                        <div class="role-code">{{ role.code }}</div>
                      </div>
                      <el-tag :type="role.status === 0 ? 'info' : 'success'" size="small" effect="plain">
                        {{ role.status === 0 ? '禁用' : '启用' }}
                      </el-tag>
                    </div>
                  </div>
                  <el-empty v-else description="尚未分配角色" :image-size="60" />
                </div>
              </section>

              <section class="grant-panel">
                <div class="panel-head">
                  <div class="panel-title">
                    <el-icon><Key /></el-icon>用户级额外权限
                    <span class="panel-count">{{ directPermissions.length }}</span>
                  </div>
                  <el-button
                    v-if="directPermissions.length"
                    link
                    type="danger"
                    size="small"
                    :icon="Delete"
                    @click="handleClearDirect"
                  >
                    清空
                  </el-button>
                </div>
                <div class="panel-body">
                  <div v-if="directPermissions.length" class="perm-chips">
                    <el-tag
                      v-for="perm in directPermissions"
                      :key="perm.id"
                      type="warning"
                      effect="plain"
                      closable
                      title="点击撤销该额外权限"
                      @close="handleRevokeDirect(perm)"
                    >
                      {{ perm.name }} · {{ perm.code }}
                    </el-tag>
                  </div>
                  <el-empty
                    v-else
                    :description="isAdminUser ? '管理员拥有全部权限，无需额外授权' : '无额外权限，权限均来自角色'"
                    :image-size="60"
                  />
                </div>
              </section>
            </div>

            <!-- 有效权限总览 -->
            <section class="grant-panel">
              <div class="panel-head grant-table-head">
                <div>
                  <div class="panel-title">
                    <el-icon><Lock /></el-icon>有效权限
                    <span class="panel-count">{{ effectivePermissions.length }}</span>
                  </div>
                  <p class="panel-hint">角色权限 ∪ 用户级权限；仅展示启用状态，管理员为全部权限</p>
                </div>
                <div class="panel-tools">
                  <el-input
                    v-model="effectiveKeyword"
                    placeholder="搜索名称 / 标识 / 路径"
                    clearable
                    :prefix-icon="Search"
                    class="effective-search"
                  />
                  <el-select v-model="effectiveTypeFilter" placeholder="全部类型" clearable class="effective-type">
                    <el-option
                      v-for="item in typeOptions"
                      :key="item.value"
                      :label="item.label"
                      :value="item.value"
                    />
                  </el-select>
                </div>
              </div>
              <el-table :data="filteredEffectivePermissions" stripe size="small" max-height="420">
                <el-table-column prop="name" label="权限名称" min-width="140" />
                <el-table-column prop="code" label="权限标识" min-width="180" show-overflow-tooltip />
                <el-table-column label="类型" width="90" align="center">
                  <template #default="{ row }">
                    <el-tag :type="typeMeta(row.type).tag" size="small" effect="plain">
                      {{ typeMeta(row.type).label }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="来源" width="100" align="center">
                  <template #default="{ row }">
                    <el-tag :type="permissionSource(row) === '额外授权' ? 'warning' : 'info'" size="small" effect="plain">
                      {{ permissionSource(row) }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column prop="path" label="路径" min-width="150" show-overflow-tooltip />
                <el-table-column prop="description" label="说明" min-width="180" show-overflow-tooltip />
                <template #empty>
                  <el-empty
                    :description="effectiveKeyword || effectiveTypeFilter ? '没有匹配的权限' : '该用户暂无有效权限'"
                    :image-size="60"
                  />
                </template>
              </el-table>
            </section>
          </template>
        </div>
      </el-tab-pane>
    </el-tabs>

    <!-- 新增 / 编辑权限 -->
    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增权限' : '编辑权限'"
      width="min(520px, 92vw)"
      @closed="handleDialogClosed"
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="80px">
        <el-form-item label="名称" prop="name">
          <el-input v-model="form.name" placeholder="如：用户列表" maxlength="64" />
        </el-form-item>
        <el-form-item label="标识" prop="code">
          <el-input v-model="form.code" placeholder="如：system:user:list" maxlength="128" />
        </el-form-item>
        <el-form-item label="类型" prop="type">
          <el-select v-model="form.type" style="width: 100%">
            <el-option v-for="item in typeOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="父级" prop="parentId">
          <el-select v-model="form.parentId" filterable style="width: 100%">
            <el-option v-for="item in parentOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="路径" prop="path">
          <el-input v-model="form.path" placeholder="资源路径 / 前端路由，选填" />
        </el-form-item>
        <el-form-item label="说明" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="2" placeholder="选填" />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="form.status" :active-value="1" :inactive-value="0" active-text="启用" inactive-text="禁用" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitPermission">确定</el-button>
      </template>
    </el-dialog>

    <!-- 新增 / 编辑角色 -->
    <el-dialog
      v-model="roleDialogVisible"
      :title="roleMode === 'create' ? '新增角色' : '编辑角色'"
      width="min(520px, 92vw)"
      @closed="handleRoleDialogClosed"
    >
      <el-form ref="roleFormRef" :model="roleForm" :rules="roleRules" label-width="80px">
        <el-form-item label="名称" prop="name">
          <el-input v-model="roleForm.name" placeholder="如：运维人员" maxlength="64" />
        </el-form-item>
        <el-form-item label="标识" prop="code">
          <el-input
            v-model="roleForm.code"
            :disabled="roleMode === 'edit'"
            placeholder="如：OPERATOR（创建后不可修改）"
            maxlength="64"
          />
        </el-form-item>
        <el-form-item label="描述" prop="description">
          <el-input v-model="roleForm.description" type="textarea" :rows="2" placeholder="选填" />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch
            v-model="roleForm.status"
            :active-value="1"
            :inactive-value="0"
            :disabled="roleForm.code === 'ADMIN'"
            active-text="启用"
            inactive-text="禁用"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="roleDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="roleSubmitting" @click="submitRole">确定</el-button>
      </template>
    </el-dialog>

    <!-- 配置角色权限 -->
    <el-dialog
      v-model="rolePermVisible"
      :title="`配置角色权限 - ${rolePermRole?.name || ''}`"
      width="min(760px, 94vw)"
      class="grant-dialog"
      align-center
    >
      <div class="dialog-tip">
        <el-icon><InfoFilled /></el-icon>
        <span>提交后全量替换该角色的权限；禁用的权限不可勾选</span>
      </div>
      <el-transfer
        v-model="rolePermChecked"
        :data="permTransferData"
        :titles="['全部权限', `已配置 ${rolePermChecked.length}`]"
        :button-texts="['移除', '添加']"
        :panel-width="230"
        :props="{ key: 'key', label: 'label', disabled: 'disabled' }"
        :filter-method="filterTransferOption"
        filterable
        filter-placeholder="搜索权限名称 / 标识"
        class="grant-transfer"
      >
        <template #default="{ option }">
          <div class="transfer-option">
            <div class="transfer-option-name">{{ option.label }}</div>
            <div class="transfer-option-desc">{{ option.desc }}</div>
          </div>
        </template>
      </el-transfer>
      <template #footer>
        <div class="dialog-footer">
          <span class="selected-hint">已选 <b>{{ rolePermChecked.length }}</b> 项</span>
          <div>
            <el-button @click="rolePermVisible = false">取消</el-button>
            <el-button type="primary" :loading="rolePermSubmitting" @click="submitRolePermissions">确定配置</el-button>
          </div>
        </div>
      </template>
    </el-dialog>

    <!-- 分配用户角色 -->
    <el-dialog v-model="roleAssignVisible" width="min(720px, 94vw)" class="grant-dialog" align-center>
      <template #header>
        <div class="dialog-head">
          <div class="dialog-icon"><el-icon><User /></el-icon></div>
          <div>
            <div class="dialog-title">分配用户角色</div>
            <div class="dialog-subtitle">为「{{ targetUserName }}」配置角色，提交后全量替换</div>
          </div>
        </div>
      </template>

      <div class="dialog-tip">
        <el-icon><InfoFilled /></el-icon>
        <span>以勾选结果替换该用户的角色；空列表表示清空，禁用角色不可勾选</span>
      </div>
      <el-transfer
        v-model="roleAssignChecked"
        :data="roleTransferData"
        :titles="roleTransferTitles"
        :button-texts="['移除', '添加']"
        :panel-width="210"
        :props="{ key: 'key', label: 'label', disabled: 'disabled' }"
        :filter-method="filterTransferOption"
        filterable
        filter-placeholder="搜索角色名称 / 标识"
        class="grant-transfer"
      >
        <template #default="{ option }">
          <div class="transfer-option">
            <div class="transfer-option-main">
              <span class="transfer-option-name">{{ option.label }}</span>
              <el-tag v-if="option.desc === 'ADMIN'" type="danger" size="small" effect="plain">管理员</el-tag>
            </div>
            <div class="transfer-option-desc">{{ option.desc }}</div>
          </div>
        </template>
      </el-transfer>

      <template #footer>
        <div class="dialog-footer">
          <div class="dialog-footer-left">
            <span class="selected-hint">已分配 <b>{{ roleAssignChecked.length }}</b> 项</span>
            <el-button
              link
              type="primary"
              size="small"
              :disabled="!roleAssignChecked.length"
              @click="roleAssignChecked = []"
            >
              清空选择
            </el-button>
          </div>
          <div>
            <el-button @click="roleAssignVisible = false">取消</el-button>
            <el-button type="primary" :loading="roleAssignSubmitting" @click="submitRoleAssign">确定分配</el-button>
          </div>
        </div>
      </template>
    </el-dialog>

    <!-- 用户级额外授权 -->
    <el-dialog v-model="directPermVisible" width="min(780px, 94vw)" class="grant-dialog" align-center>
      <template #header>
        <div class="dialog-head">
          <div class="dialog-icon dialog-icon-warn"><el-icon><Key /></el-icon></div>
          <div>
            <div class="dialog-title">用户级额外授权</div>
            <div class="dialog-subtitle">为「{{ targetUserName }}」追加角色之外的权限，提交后全量替换</div>
          </div>
        </div>
      </template>

      <div class="dialog-tip dialog-tip-warn">
        <el-icon><InfoFilled /></el-icon>
        <span>用户最终权限 = 角色权限 ∪ 此处权限；禁用权限不可勾选，清空表示移除全部额外授权</span>
      </div>
      <el-transfer
        v-model="directPermChecked"
        :data="permTransferData"
        :titles="directPermTransferTitles"
        :button-texts="['移除', '添加']"
        :panel-width="230"
        :props="{ key: 'key', label: 'label', disabled: 'disabled' }"
        :filter-method="filterTransferOption"
        filterable
        filter-placeholder="搜索权限名称 / 标识"
        class="grant-transfer"
      >
        <template #default="{ option }">
          <div class="transfer-option">
            <div class="transfer-option-name">{{ option.label }}</div>
            <div class="transfer-option-desc">{{ option.desc }}</div>
          </div>
        </template>
      </el-transfer>

      <template #footer>
        <div class="dialog-footer">
          <div class="dialog-footer-left">
            <span class="selected-hint">已授权 <b>{{ directPermChecked.length }}</b> 项</span>
            <el-button
              link
              type="primary"
              size="small"
              :disabled="!directPermChecked.length"
              @click="directPermChecked = []"
            >
              清空选择
            </el-button>
          </div>
          <div>
            <el-button @click="directPermVisible = false">取消</el-button>
            <el-button type="primary" :loading="directPermSubmitting" @click="submitDirectPermissions">确定授权</el-button>
          </div>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
  flex-wrap: wrap;
}

.search-input {
  width: 240px;
}

.type-select {
  width: 130px;
}

.toolbar-actions {
  display: flex;
  gap: 8px;
  margin-left: auto;
}

.user-select {
  width: 300px;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

/* ---------------- 穿梭框弹框 ---------------- */
.grant-dialog :deep(.el-dialog) {
  border-radius: 16px;
  overflow: hidden;
}

.grant-dialog :deep(.el-dialog__header) {
  margin-right: 0;
  padding: 18px 24px 14px;
  border-bottom: 1px solid #f0f2f5;
}

.grant-dialog :deep(.el-dialog__headerbtn) {
  top: 18px;
  right: 20px;
}

.grant-dialog :deep(.el-dialog__body) {
  padding: 18px 24px;
}

.grant-dialog :deep(.el-dialog__footer) {
  padding: 14px 24px;
  border-top: 1px solid #f0f2f5;
}

.dialog-head {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-right: 32px;
}

.dialog-icon {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  background: #eef1ff;
  color: #4d6bfe;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  flex-shrink: 0;
}

.dialog-icon-warn {
  background: #fff4e5;
  color: #e69500;
}

.dialog-title {
  font-size: 16px;
  font-weight: 600;
  color: #1f2329;
}

.dialog-subtitle {
  margin-top: 3px;
  font-size: 12px;
  color: #8a90a0;
}

.dialog-tip {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  margin-bottom: 14px;
  border-radius: 8px;
  background: #f5f7ff;
  color: #5a6070;
  font-size: 12px;
  line-height: 1.5;
}

.dialog-tip .el-icon {
  color: #4d6bfe;
  flex-shrink: 0;
}

.dialog-tip-warn {
  background: #fff8ec;
}

.dialog-tip-warn .el-icon {
  color: #e69500;
}

.grant-transfer :deep(.el-transfer-panel) {
  border-color: #e9edf5;
  border-radius: 10px;
  overflow: hidden;
}

.grant-transfer :deep(.el-transfer-panel__header) {
  background: #fafbfd;
  border-bottom: 1px solid #eef0f4;
}

.grant-transfer :deep(.el-transfer-panel__body) {
  min-height: 300px;
}

/* 双行自定义选项：覆盖 Element Plus 默认的 30px 固定行高，避免名称与标识重叠 */
.grant-transfer {
  --el-transfer-item-height: 48px;
}

.grant-transfer :deep(.el-transfer-panel__item) {
  height: var(--el-transfer-item-height);
  line-height: 1.4;
  box-sizing: border-box;
  padding-top: 5px;
}

.grant-transfer :deep(.el-transfer-panel__item.el-checkbox .el-checkbox__label) {
  line-height: 1.4;
  white-space: normal;
  padding-left: 26px;
}

.grant-transfer :deep(.el-transfer__buttons .el-button) {
  border-radius: 8px;
}

.transfer-option {
  display: flex;
  flex-direction: column;
  gap: 2px;
  line-height: 1.4;
  width: 100%;
  overflow: hidden;
}

.transfer-option-main {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.transfer-option-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.transfer-option-desc {
  font-size: 11px;
  color: #8a90a0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dialog-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.dialog-footer-left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.selected-hint {
  font-size: 12px;
  color: #8a90a0;
}

.selected-hint b {
  color: #4d6bfe;
  font-weight: 600;
}

/* ---------------- 用户授权 ---------------- */
.grant-layout {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.grant-hero {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  flex-wrap: wrap;
  padding: 20px 24px;
  background: #ffffff;
  border: 1px solid #e9edf5;
  border-radius: 14px;
  box-shadow: 0 2px 10px rgba(31, 35, 41, 0.03);
}

.grant-hero-main {
  flex: 1;
  min-width: 260px;
}

.grant-field-label {
  font-size: 12px;
  color: #8a90a0;
  margin-bottom: 8px;
}

.user-option {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.user-option-email {
  font-size: 12px;
  color: #909399;
}

.selected-user {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid #f0f2f5;
}

.selected-avatar {
  background: linear-gradient(135deg, #4d6bfe, #7c94ff);
  font-size: 15px;
  flex-shrink: 0;
}

.selected-user-text {
  min-width: 0;
}

.selected-user-name {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 15px;
  font-weight: 600;
  color: #1f2329;
}

.selected-user-sub {
  margin-top: 3px;
  font-size: 12px;
  color: #8a90a0;
}

.dot {
  margin: 0 6px;
}

.grant-hero-actions {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

.grant-hero-actions :deep(.el-button) {
  border-radius: 8px;
}

.grant-alert {
  margin: 0;
  border-radius: 10px;
}

.grant-blank {
  background: #ffffff;
  border: 1px solid #e9edf5;
  border-radius: 14px;
  padding: 28px 16px;
}

.grant-overview {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 16px;
  align-items: stretch;
}

.grant-panel {
  background: #ffffff;
  border: 1px solid #e9edf5;
  border-radius: 14px;
  overflow: hidden;
  box-shadow: 0 2px 10px rgba(31, 35, 41, 0.03);
}

.panel-head {
  min-height: 52px;
  padding: 12px 20px;
  border-bottom: 1px solid #f0f2f5;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.panel-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 600;
  color: #1f2329;
}

.panel-title .el-icon {
  color: #4d6bfe;
  font-size: 16px;
}

.panel-count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 22px;
  height: 20px;
  padding: 0 6px;
  border-radius: 10px;
  background: #eef1ff;
  color: #4d6bfe;
  font-size: 12px;
  font-weight: 500;
}

.panel-hint {
  margin: 5px 0 0;
  font-size: 12px;
  color: #8a90a0;
}

.panel-body {
  padding: 16px 20px 20px;
  min-height: 168px;
}

.role-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.role-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  background: #fafbfd;
  border: 1px solid #eef0f4;
  border-radius: 10px;
}

.role-icon {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  background: #eef1ff;
  color: #4d6bfe;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.role-info {
  flex: 1;
  min-width: 0;
}

.role-name {
  font-size: 13px;
  font-weight: 600;
  color: #1f2329;
}

.role-code {
  margin-top: 2px;
  font-size: 12px;
  color: #8a90a0;
}

.perm-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.perm-chips :deep(.el-tag) {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
}

.grant-table-head {
  align-items: flex-start;
  padding: 16px 20px;
}

.panel-tools {
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

.effective-search {
  width: 220px;
}

.effective-type {
  width: 120px;
}

.grant-panel :deep(.el-table th.el-table__cell) {
  background: #fafbfd;
  color: #5a6070;
  font-weight: 500;
}

@media (max-width: 960px) {
  .grant-overview {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 768px) {
  .search-input,
  .type-select,
  .user-select,
  .effective-search,
  .effective-type {
    width: 100%;
  }

  .toolbar-actions {
    margin-left: 0;
    width: 100%;
  }

  .pagination {
    justify-content: center;
  }

  .grant-hero {
    padding: 16px;
  }

  .grant-hero-actions,
  .panel-tools {
    width: 100%;
  }

  .grant-hero-actions :deep(.el-button) {
    flex: 1;
    margin-left: 0;
  }

  .panel-tools {
    flex-direction: column;
  }

  .grant-table-head {
    flex-direction: column;
  }

  .grant-dialog :deep(.el-dialog__header),
  .grant-dialog :deep(.el-dialog__body),
  .grant-dialog :deep(.el-dialog__footer) {
    padding-left: 16px;
    padding-right: 16px;
  }
}

@media (max-width: 640px) {
  .grant-transfer :deep(.el-transfer) {
    flex-direction: column;
    align-items: stretch;
  }

  .grant-transfer :deep(.el-transfer-panel) {
    width: 100% !important;
  }

  .grant-transfer :deep(.el-transfer-panel__body) {
    min-height: 160px;
    max-height: 220px;
  }

  .grant-transfer :deep(.el-transfer__buttons) {
    display: flex !important;
    flex-direction: row;
    justify-content: center;
    gap: 12px;
    padding: 8px 0;
  }

  .grant-transfer :deep(.el-transfer__button) {
    margin: 0 !important;
  }

  .dialog-footer {
    flex-direction: column;
    align-items: stretch;
  }

  .dialog-footer-left {
    justify-content: space-between;
  }

  .dialog-footer > div:last-child {
    display: flex;
  }

  .dialog-footer > div:last-child :deep(.el-button) {
    flex: 1;
    margin-left: 0;
  }
}
</style>
