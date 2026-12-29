<script setup>
import { computed, onMounted, ref } from 'vue'
import {
  Download,
  Refresh,
  TrendCharts,
  Upload,
  User,
} from '@element-plus/icons-vue'
import TokenUsageChart from '../components/TokenUsageChart.vue'
import { fetchUserCount } from '../api/user'
import { fetchTokenUsageStats } from '../api/usage'

const userTotal = ref(0)
const userLoading = ref(false)
const usageLoading = ref(false)
const usageError = ref(false)
const usageStats = ref({
  totalRequests: 0,
  totalInputTokens: 0,
  totalOutputTokens: 0,
  totalTokens: 0,
  byModel: [],
})

const byModel = computed(() => usageStats.value?.byModel || [])

const statCards = computed(() => [
  { label: '用户总数（实时）', value: userTotal.value, loading: userLoading.value, icon: User, color: '#409eff' },
  { label: '累计 Token 消耗', value: usageStats.value.totalTokens, loading: usageLoading.value, icon: TrendCharts, color: '#4d6bfe' },
  { label: '累计输入 Token', value: usageStats.value.totalInputTokens, loading: usageLoading.value, icon: Upload, color: '#22c3a8' },
  { label: '累计输出 Token', value: usageStats.value.totalOutputTokens, loading: usageLoading.value, icon: Download, color: '#f5a623' },
])

function formatNumber(value) {
  return Number(value || 0).toLocaleString('zh-CN')
}

async function loadUserTotal() {
  userLoading.value = true
  try {
    userTotal.value = Number(await fetchUserCount()) || 0
  } catch {
    userTotal.value = 0
  } finally {
    userLoading.value = false
  }
}

async function loadUsageStats() {
  usageLoading.value = true
  usageError.value = false
  try {
    const stats = await fetchTokenUsageStats()
    usageStats.value = {
      totalRequests: Number(stats?.totalRequests || 0),
      totalInputTokens: Number(stats?.totalInputTokens || 0),
      totalOutputTokens: Number(stats?.totalOutputTokens || 0),
      totalTokens: Number(stats?.totalTokens || 0),
      byModel: Array.isArray(stats?.byModel) ? stats.byModel : [],
    }
  } catch {
    usageError.value = true
    usageStats.value = {
      totalRequests: 0,
      totalInputTokens: 0,
      totalOutputTokens: 0,
      totalTokens: 0,
      byModel: [],
    }
  } finally {
    usageLoading.value = false
  }
}

onMounted(() => {
  loadUserTotal()
  loadUsageStats()
})
</script>

<template>
  <div class="dashboard">
    <el-row :gutter="16" class="stat-row">
      <el-col v-for="card in statCards" :key="card.label" :xs="24" :sm="12" :md="6">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon" :style="{ backgroundColor: card.color }">
            <el-icon :size="22"><component :is="card.icon" /></el-icon>
          </div>
          <div class="stat-content">
            <div class="stat-value">
              <el-skeleton v-if="card.loading" :rows="1" animated />
              <template v-else>{{ formatNumber(card.value) }}</template>
            </div>
            <div class="stat-label">{{ card.label }}</div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="chart-card">
      <template #header>
        <div class="card-head">
          <div class="card-head-text">
            <span class="card-title">各模型 Token 消耗</span>
            <span class="card-sub">
              共 {{ formatNumber(usageStats.totalRequests) }} 次问答 · {{ byModel.length }} 个模型
            </span>
          </div>
          <div class="card-head-actions">
            <span v-if="usageError" class="card-error">统计加载失败</span>
            <el-button :icon="Refresh" size="small" :loading="usageLoading" @click="loadUsageStats">
              刷新
            </el-button>
          </div>
        </div>
      </template>
      <TokenUsageChart :by-model="byModel" :loading="usageLoading" />
    </el-card>
  </div>
</template>

<style scoped>
.dashboard {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.stat-card :deep(.el-card__body) {
  display: flex;
  align-items: center;
  gap: 14px;
  min-height: 92px;
}

.stat-icon {
  width: 48px;
  height: 48px;
  border-radius: 10px;
  color: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.stat-content {
  min-width: 0;
  flex: 1;
}

.stat-value {
  font-size: 24px;
  font-weight: 600;
  line-height: 1.2;
  color: #1f2430;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.stat-label {
  font-size: 12px;
  color: #8a90a0;
  margin-top: 6px;
}

.chart-card :deep(.el-card__header) {
  padding: 14px 20px;
  border-bottom: 1px solid #eef0f4;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.card-head-text {
  display: flex;
  align-items: baseline;
  gap: 10px;
  flex-wrap: wrap;
}

.card-title {
  font-size: 15px;
  font-weight: 600;
  color: #1f2430;
}

.card-sub {
  font-size: 12px;
  color: #8a90a0;
}

.card-head-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.card-error {
  font-size: 12px;
  color: #e69500;
}

@media (max-width: 640px) {
  .stat-card :deep(.el-card__body) {
    min-height: 76px;
    gap: 12px;
  }

  .stat-icon {
    width: 40px;
    height: 40px;
  }

  .stat-value {
    font-size: 20px;
  }
}
</style>
