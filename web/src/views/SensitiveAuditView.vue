<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  Clock,
  Document,
  Refresh,
  Search,
  View,
  WarningFilled,
} from '@element-plus/icons-vue'
import { fetchSensitiveAccessLogs } from '../api/user'

const props = defineProps({
  currentUserId: { type: [Number, String], default: null },
})

const loading = ref(false)
const logs = ref([])
const total = ref(0)
const currentPage = ref(1)
const pageSize = ref(10)
const onlyMine = ref(false)
const filters = reactive({
  targetUserId: null,
  operatorId: null,
})
const detailVisible = ref(false)
const detailRow = ref(null)

const operatorCount = computed(() => new Set(logs.value.map((item) => item.operatorId)).size)
const latestTime = computed(() => logs.value[0]?.createTime || '-')

function splitFields(fields) {
  return String(fields || '')
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
}

async function loadLogs(resetPage = false) {
  if (resetPage) currentPage.value = 1
  loading.value = true
  try {
    const params = {
      current: currentPage.value,
      size: pageSize.value,
    }
    if (filters.targetUserId !== null && filters.targetUserId !== '') {
      params.targetUserId = filters.targetUserId
    }
    if (filters.operatorId !== null && filters.operatorId !== '') {
      params.operatorId = filters.operatorId
    }
    const page = await fetchSensitiveAccessLogs(params)
    logs.value = page?.records || []
    total.value = Number(page?.total || 0)
  } catch (error) {
    logs.value = []
    total.value = 0
    ElMessage.error(error?.message || '加载审计记录失败')
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  loadLogs(true)
}

function handleReset() {
  filters.targetUserId = null
  filters.operatorId = null
  onlyMine.value = false
  loadLogs(true)
}

function handleOnlyMineChange(checked) {
  const uid = props.currentUserId != null ? Number(props.currentUserId) : null
  if (checked && uid != null) {
    filters.operatorId = uid
  } else if (!checked && uid != null && Number(filters.operatorId) === uid) {
    filters.operatorId = null
  }
  loadLogs(true)
}

function handleOpenDetail(row) {
  detailRow.value = row
  detailVisible.value = true
}

onMounted(() => loadLogs())
</script>

<template>
  <div class="audit-page">
    <section class="audit-hero">
      <div class="audit-hero-main">
        <div class="audit-heading">
          <span class="audit-icon"><el-icon :size="20"><Document /></el-icon></span>
          <div>
            <h1>敏感信息审计</h1>
            <p>追踪手机号、邮箱等敏感字段的明文查看行为，所有操作按时间倒序留痕</p>
          </div>
        </div>
        <div class="audit-tags">
          <el-tag type="warning" effect="plain" size="small">
            <el-icon><WarningFilled /></el-icon>
            权限受控
          </el-tag>
          <el-tag type="info" effect="plain" size="small">system:user:sensitive:view</el-tag>
        </div>
      </div>

      <div class="audit-summary">
        <div class="summary-item">
          <div class="summary-label">留痕总数</div>
          <div class="summary-value">{{ total }}</div>
        </div>
        <div class="summary-item">
          <div class="summary-label">当前页记录</div>
          <div class="summary-value">{{ logs.length }}</div>
        </div>
        <div class="summary-item">
          <div class="summary-label">当前页操作人</div>
          <div class="summary-value">{{ operatorCount }}</div>
        </div>
        <div class="summary-item">
          <div class="summary-label">最近查看时间</div>
          <div class="summary-value summary-time">
            <el-icon><Clock /></el-icon>
            {{ latestTime }}
          </div>
        </div>
      </div>
    </section>

    <section class="audit-panel">
      <div class="filter-bar">
        <div class="filter-fields">
          <el-input-number
            v-model="filters.targetUserId"
            :controls="false"
            :min="1"
            placeholder="目标用户 ID"
            class="filter-input"
            @keyup.enter="handleSearch"
          />
          <el-input-number
            v-model="filters.operatorId"
            :controls="false"
            :min="1"
            placeholder="操作人 ID"
            class="filter-input"
            @keyup.enter="handleSearch"
          />
          <el-switch
            v-if="currentUserId != null"
            v-model="onlyMine"
            active-text="仅看我的操作"
            @change="handleOnlyMineChange"
          />
        </div>
        <div class="filter-actions">
          <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleReset">重置</el-button>
        </div>
      </div>

      <div class="panel-tip">
        <el-icon><WarningFilled /></el-icon>
        <span>审计日志仅记录操作人、目标用户、查看字段与访问来源，不保存任何明文敏感值。</span>
      </div>

      <el-table
        v-loading="loading"
        :data="logs"
        class="audit-table"
        stripe
        row-key="id"
      >
        <el-table-column prop="id" label="留痕 ID" width="80" align="center" />
        <el-table-column prop="messageId" label="留痕编号" min-width="180" show-overflow-tooltip />
        <el-table-column label="操作人" min-width="110">
          <template #default="{ row }">
            <div class="cell-user">
              <span class="cell-primary">{{ row.operatorUsername || '-' }}</span>
              <span class="cell-sub">ID {{ row.operatorId }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="目标用户" min-width="110">
          <template #default="{ row }">
            <div class="cell-user">
              <span class="cell-primary">{{ row.targetUsername || '-' }}</span>
              <span class="cell-sub">ID {{ row.targetUserId }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="查看字段" min-width="110">
          <template #default="{ row }">
            <el-tag
              v-for="field in splitFields(row.fields)"
              :key="field"
              size="small"
              effect="plain"
              class="field-tag"
            >
              {{ field }}
            </el-tag>
            <span v-if="!splitFields(row.fields).length">-</span>
          </template>
        </el-table-column>
        <el-table-column prop="clientIp" label="操作 IP" min-width="110" show-overflow-tooltip />
        <el-table-column label="User-Agent" min-width="140" show-overflow-tooltip>
          <template #default="{ row }">
            <span class="ua-text">{{ row.userAgent || '-' }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="查看时间" min-width="150" align="center" />
        <el-table-column label="详情" width="70" align="center">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :icon="View" @click="handleOpenDetail(row)">
              查看
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty :description="loading ? '加载中...' : '暂无敏感信息访问留痕'" :image-size="80" />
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
          @current-change="loadLogs()"
          @size-change="loadLogs(true)"
        />
      </div>
    </section>

    <el-dialog v-model="detailVisible" title="留痕详情" width="min(560px, 94vw)" align-center>
      <template v-if="detailRow">
        <div class="detail-list">
          <div class="detail-row"><span>记录编号</span><strong>{{ detailRow.id }}</strong></div>
          <div class="detail-row"><span>留痕编号</span><strong>{{ detailRow.messageId || '-' }}</strong></div>
          <div class="detail-row">
            <span>操作人</span>
            <strong>{{ detailRow.operatorUsername || '-' }}（ID {{ detailRow.operatorId }}）</strong>
          </div>
          <div class="detail-row">
            <span>目标用户</span>
            <strong>{{ detailRow.targetUsername || '-' }}（ID {{ detailRow.targetUserId }}）</strong>
          </div>
          <div class="detail-row"><span>查看字段</span><strong>{{ detailRow.fields || '-' }}</strong></div>
          <div class="detail-row"><span>操作 IP</span><strong>{{ detailRow.clientIp || '-' }}</strong></div>
          <div class="detail-row"><span>查看时间</span><strong>{{ detailRow.createTime || '-' }}</strong></div>
          <div class="detail-block">
            <span>User-Agent</span>
            <p>{{ detailRow.userAgent || '-' }}</p>
          </div>
        </div>
      </template>
      <template #footer>
        <el-button type="primary" @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.audit-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}

.audit-hero {
  background: #ffffff;
  border: 1px solid #eef0f4;
  border-radius: 12px;
  padding: 20px 24px;
}

.audit-hero-main {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.audit-heading {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.audit-icon {
  width: 40px;
  height: 40px;
  border-radius: 10px;
  background: #eef4ff;
  color: #4d6bfe;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.audit-heading h1 {
  margin: 0;
  font-size: 18px;
  font-weight: 600;
  color: #1f2430;
}

.audit-heading p {
  margin: 4px 0 0;
  font-size: 12px;
  color: #8a90a0;
}

.audit-tags {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.audit-tags :deep(.el-tag) {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.audit-summary {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-top: 20px;
  padding-top: 18px;
  border-top: 1px solid #f0f2f6;
}

.summary-item {
  min-width: 0;
}

.summary-label {
  font-size: 12px;
  color: #8a90a0;
}

.summary-value {
  margin-top: 6px;
  font-size: 20px;
  font-weight: 600;
  color: #1f2430;
  display: flex;
  align-items: center;
  gap: 6px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.summary-time {
  font-size: 14px;
  font-weight: 500;
  color: #4d5568;
}

.summary-time .el-icon {
  color: #8a90a0;
  flex-shrink: 0;
}

.audit-panel {
  background: #ffffff;
  border: 1px solid #eef0f4;
  border-radius: 12px;
  padding: 18px 20px 20px;
  min-width: 0;
}

.filter-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.filter-fields,
.filter-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.filter-input {
  width: 150px;
}

.panel-tip {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 14px 0;
  padding: 8px 12px;
  border-radius: 8px;
  background: #fafbfd;
  color: #8a90a0;
  font-size: 12px;
  line-height: 1.5;
}

.panel-tip .el-icon {
  color: #4d6bfe;
  flex-shrink: 0;
}

.audit-table {
  --el-table-border-color: #eef0f4;
  width: 100%;
}

.cell-user {
  display: flex;
  flex-direction: column;
  gap: 2px;
  line-height: 1.35;
}

.cell-primary {
  font-size: 13px;
  color: #1f2430;
  font-weight: 500;
}

.cell-sub {
  font-size: 11px;
  color: #8a90a0;
}

.field-tag {
  margin-right: 4px;
}

.ua-text {
  font-size: 12px;
  color: #5b6375;
}

.pagination {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}

.detail-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.detail-row {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 16px;
  font-size: 13px;
  padding-bottom: 10px;
  border-bottom: 1px solid #f2f4f8;
}

.detail-row > span,
.detail-block > span {
  color: #8a90a0;
  flex-shrink: 0;
}

.detail-row > strong {
  color: #1f2430;
  font-weight: 500;
  text-align: right;
  word-break: break-all;
}

.detail-block {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 13px;
}

.detail-block p {
  margin: 0;
  padding: 10px 12px;
  border-radius: 8px;
  background: #fafbfd;
  color: #4d5568;
  word-break: break-all;
  line-height: 1.5;
}

@media (max-width: 900px) {
  .audit-summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .audit-hero,
  .audit-panel {
    padding: 16px;
  }

  .filter-fields,
  .filter-actions {
    width: 100%;
  }

  .filter-input {
    flex: 1;
    min-width: 130px;
  }

  .filter-actions .el-button {
    flex: 1;
    margin-left: 0;
  }

  .pagination {
    justify-content: center;
  }
}
</style>
