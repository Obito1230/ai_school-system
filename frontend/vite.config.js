import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 开发：5173 端口，/api 代理到 Java 后端 8000；生产：构建产物直接进 Spring Boot static，
// 由同一个端口托管，入口路径与旧版保持一致（/app、/elder、/admin）。
export default defineConfig({
  plugins: [vue()],
  base: '/',
  build: {
    outDir: '../server/src/main/resources/static',
    emptyOutDir: true,
    chunkSizeWarningLimit: 900
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8000',
        changeOrigin: true
      }
    }
  }
})
