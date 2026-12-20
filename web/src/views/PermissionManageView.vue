<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Delete,
  Edit,
  Key,
  Plus,
  Refresh,
  Search,
  Setting,
  User,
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
    label: `${p.name}（${p.code}）`,
    disabled: p.status !== 1,
  })),
)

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
    label: `${r.name}（${r.code}）`,
    disabled: r.status !== 1,
  })),
)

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
        <el-card shadow="never" v-loading="accessLoading">
          <div class="toolbar">
            <el-select
              v-model="selectedUserId"
              filterable
              remote
              clearable
              reserve-keyword
              placeholder="输入用户名搜索"
              :remote-method="remoteUserSearch"
              :loading="userLoading"
              class="user-select"
            >
              <el-option
                v-for="user in userOptions"
                :key="user.id"
                :label="`${user.username}（${user.email || '无邮箱'}）`"
                :value="user.id"
              />
            </el-select>
            <div class="toolbar-actions">
              <el-button type="primary" :icon="User" @click="openRoleAssign">分配角色</el-button>
              <el-button :icon="Setting" @click="openDirectPermissions">额外授权</el-button>
              <el-button type="danger" plain :icon="Delete" @click="handleClearRoles">清空角色</el-button>
            </div>
          </div>

          <el-alert
            v-if="isAdminUser"
            type="success"
            :closable="false"
            show-icon
            title="该用户拥有 ADMIN 角色，默认拥有系统全部权限"
            class="admin-tip"
          />

          <el-row :gutter="16">
            <el-col :xs="24" :md="10">
              <el-card shadow="never" class="sub-card">
                <template #header>用户角色</template>
                <el-table :data="userRoles" border size="small">
                  <el-table-column prop="id" label="ID" width="60" align="center" />
                  <el-table-column prop="name" label="角色名称" min-width="110" />
                  <el-table-column prop="code" label="标识" min-width="100" />
                  <template #empty>
                    <el-empty description="暂无角色" :image-size="60" />
                  </template>
                </el-table>
              </el-card>
            </el-col>

            <el-col :xs="24" :md="14">
              <el-card shadow="never" class="sub-card">
                <template #header>用户级额外权限（可单独撤销）</template>
                <el-table :data="directPermissions" border size="small">
                  <el-table-column prop="id" label="ID" width="60" align="center" />
                  <el-table-column prop="name" label="权限名称" min-width="120" />
                  <el-table-column prop="code" label="权限标识" min-width="160" show-overflow-tooltip />
                  <el-table-column label="操作" width="90" align="center">
                    <template #default="{ row }">
                      <el-button link type="danger" size="small" @click="handleRevokeDirect(row)">撤销</el-button>
                    </template>
                  </el-table-column>
                  <template #empty>
                    <el-empty description="无用户级额外权限" :image-size="60" />
                  </template>
                </el-table>
                <div class="sub-card-footer">
                  <el-button type="danger" plain size="small" @click="handleClearDirect">清空额外权限</el-button>
                </div>
              </el-card>
            </el-col>
          </el-row>

          <el-card shadow="never" class="sub-card">
            <template #header>
              有效权限（角色权限 ∪ 用户级权限；仅展示启用状态，管理员为全部权限）
              <el-tag type="info" size="small" class="effective-count">{{ effectivePermissions.length }}</el-tag>
            </template>
            <el-table :data="effectivePermissions" border stripe size="small" max-height="420">
              <el-table-column prop="id" label="ID" width="70" align="center" />
              <el-table-column prop="name" label="权限名称" min-width="130" />
              <el-table-column prop="code" label="权限标识" min-width="180" />
              <el-table-column label="类型" width="90" align="center">
                <template #default="{ row }">
                  <el-tag :type="typeMeta(row.type).tag" size="small">{{ typeMeta(row.type).label }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="path" label="路径" min-width="150" show-overflow-tooltip />
              <el-table-column prop="description" label="说明" min-width="180" show-overflow-tooltip />
              <template #empty>
                <el-empty :description="selectedUserId ? '该用户暂无有效权限' : '请先选择用户'" :image-size="60" />
              </template>
            </el-table>
          </el-card>
        </el-card>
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
    >
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="提交后全量替换该角色的权限；禁用的权限不可勾选"
        class="transfer-tip"
      />
      <el-transfer
        v-model="rolePermChecked"
        :data="permTransferData"
        :titles="['全部权限', '已配置权限']"
        :panel-width="230"
        :props="{ key: 'key', label: 'label', disabled: 'disabled' }"
        filterable
        filter-placeholder="搜索权限"
      />
      <template #footer>
        <el-button @click="rolePermVisible = false">取消</el-button>
        <el-button type="primary" :loading="rolePermSubmitting" @click="submitRolePermissions">确定配置</el-button>
      </template>
    </el-dialog>

    <!-- 分配用户角色 -->
    <el-dialog v-model="roleAssignVisible" title="分配用户角色（全量替换）" width="min(560px, 94vw)">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="提交后将以勾选结果替换该用户的角色；空列表表示清空"
        class="transfer-tip"
      />
      <el-transfer
        v-model="roleAssignChecked"
        :data="roleTransferData"
        :titles="['全部角色', '已分配角色']"
        :panel-width="190"
        :props="{ key: 'key', label: 'label', disabled: 'disabled' }"
        filterable
        filter-placeholder="搜索角色"
      />
      <template #footer>
        <el-button @click="roleAssignVisible = false">取消</el-button>
        <el-button type="primary" :loading="roleAssignSubmitting" @click="submitRoleAssign">确定分配</el-button>
      </template>
    </el-dialog>

    <!-- 用户级额外授权 -->
    <el-dialog v-model="directPermVisible" title="用户级额外授权（全量替换）" width="min(760px, 94vw)">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="此处为角色之外的额外授权；用户最终权限 = 角色权限 ∪ 此处权限"
        class="transfer-tip"
      />
      <el-transfer
        v-model="directPermChecked"
        :data="permTransferData"
        :titles="['全部权限', '额外权限']"
        :panel-width="230"
        :props="{ key: 'key', label: 'label', disabled: 'disabled' }"
        filterable
        filter-placeholder="搜索权限"
      />
      <template #footer>
        <el-button @click="directPermVisible = false">取消</el-button>
        <el-button type="primary" :loading="directPermSubmitting" @click="submitDirectPermissions">确定授权</el-button>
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

.sub-card {
  margin-bottom: 16px;
}

.sub-card-footer {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}

.effective-count {
  margin-left: 8px;
}

.admin-tip,
.transfer-tip {
  margin-bottom: 16px;
}

@media (max-width: 768px) {
  .search-input,
  .type-select,
  .user-select {
    width: 100%;
  }

  .toolbar-actions {
    margin-left: 0;
    width: 100%;
  }

  .pagination {
    justify-content: center;
  }
}
</style>
