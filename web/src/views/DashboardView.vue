<script setup>
import { onMounted, ref } from 'vue'
import { ChatDotRound, User } from '@element-plus/icons-vue'
import { fetchUsers } from '../api/user'

const emit = defineEmits(['navigate'])

const userTotal = ref(0)
const loading = ref(false)

async function loadStat() {
  loading.value = true
  try {
    const page = await fetchUsers({ current: 1, size: 1 })
    userTotal.value = Number(page?.total || 0)
  } catch {
    userTotal.value = 0
  } finally {
    loading.value = false
  }
}

onMounted(loadStat)
</script>

<template>
  <div>
    <el-row :gutter="16">
      <el-col :xs="24" :sm="12" :md="8">
        <el-card shadow="hover" class="stat-card">
          <div class="stat-icon" style="background-color: #409eff">
            <el-icon :size="26"><User /></el-icon>
          </div>
          <div class="stat-content">
            <div class="stat-value">
              <el-skeleton v-if="loading" :rows="1" animated />
              <template v-else>{{ userTotal }}</template>
            </div>
            <div class="stat-label">用户总数（实时）</div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="welcome-card">
      <template #header>
        <span>欢迎使用 CloudPlatform 管理平台</span>
      </template>
      <p>
        当前项目基于
        <el-tag class="tech-tag">Vue 3</el-tag>
        +
        <el-tag class="tech-tag" type="success">Vite</el-tag>
        +
        <el-tag class="tech-tag" type="warning">Element Plus</el-tag>
        构建，登录注册、权限管理与 AI 助手已接入后端服务。
      </p>
      <el-button type="primary" :icon="ChatDotRound" @click="emit('navigate', 'ai-chat')">
        前往 AI 助手
      </el-button>
      <el-button :icon="User" @click="emit('navigate', 'users')">
        前往用户管理
      </el-button>
    </el-card>
  </div>
</template>

<style scoped>
.stat-card {
  margin-bottom: 16px;
}

.stat-card :deep(.el-card__body) {
  display: flex;
  align-items: center;
  gap: 16px;
}

.stat-icon {
  width: 56px;
  height: 56px;
  border-radius: 8px;
  color: #ffffff;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.stat-value {
  min-width: 80px;
  font-size: 26px;
  font-weight: 600;
  line-height: 1.2;
  color: #303133;
}

.stat-label {
  font-size: 13px;
  color: #909399;
  margin-top: 4px;
}

.tech-tag {
  margin: 0 4px;
}
</style>
