import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

export default defineConfig({
  plugins: [vue()],
  server: {
    // true = 监听 0.0.0.0，局域网里用你的 IP 也能打开（不只是 localhost）
    host: true,
    port: 5173,
    strictPort: true,
    proxy: {
      // 代理到同一台机器上的后端
      '/api': 'http://localhost:8899'
    }
  },
  build: {
    // 直接吐到后端资源目录，mvn package 时一起打进去
    outDir: '../backend/src/main/resources/static',
    emptyOutDir: true
  }
})
