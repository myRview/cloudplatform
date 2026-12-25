import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue()],
  server: {
    proxy: {
      // AI 助手服务独立运行在 8002，context-path 同样为 /api；
      // 必须先于通用 /api 规则匹配，否则 SSE 会被转发到 user-service。
      '/api/agent': {
        target: 'http://localhost:8002',
        changeOrigin: true,
      },
      // 后端 user-service 端口 8001、context-path /api，代理时保留 /api 前缀
      '/api': {
        target: 'http://localhost:8001',
        changeOrigin: true,
      },
    },
  },
})
