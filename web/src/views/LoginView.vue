<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Lock, Platform, User } from '@element-plus/icons-vue'
import { login } from '../api/auth'
import { setCachedUser, setToken } from '../utils/auth'

const emit = defineEmits(['success', 'go-register'])

const formRef = ref()
const loading = ref(false)
const form = reactive({
  username: '',
  password: '',
  remember: true,
})

const rules = {
  username: [{ required: true, message: '请输入用户名 / 邮箱 / 手机号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

async function handleSubmit() {
  try {
    await formRef.value.validate()
  } catch {
    return
  }

  loading.value = true
  try {
    const user = await login({
      username: form.username.trim(),
      password: form.password,
    })
    setToken(user.token, form.remember)
    setCachedUser({ id: user.id, username: user.username })
    ElMessage.success('登录成功')
    emit('success', user)
  } catch (error) {
    ElMessage.error(error.message || '登录失败，请稍后重试')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-shell">
    <el-card class="auth-card" shadow="always">
      <div class="auth-brand">
        <div class="auth-logo"><el-icon :size="28"><Platform /></el-icon></div>
        <h1>CloudPlatform</h1>
        <p>管理平台登录</p>
      </div>

      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        size="large"
        @keyup.enter="handleSubmit"
      >
        <el-form-item label="账号" prop="username">
          <el-input
            v-model="form.username"
            :prefix-icon="User"
            placeholder="用户名 / 邮箱 / 手机号"
            clearable
            autocomplete="username"
          />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            :prefix-icon="Lock"
            type="password"
            show-password
            placeholder="请输入密码"
            autocomplete="current-password"
          />
        </el-form-item>
        <div class="auth-form-extra">
          <el-checkbox v-model="form.remember">记住我</el-checkbox>
          <span class="auth-tip">忘记密码请联系管理员</span>
        </div>
        <el-button
          type="primary"
          size="large"
          class="auth-submit"
          :loading="loading"
          @click="handleSubmit"
        >
          登 录
        </el-button>
      </el-form>

      <div class="auth-footer">
        还没有账号？
        <el-button link type="primary" @click="emit('go-register')">立即注册</el-button>
      </div>
    </el-card>
  </div>
</template>
