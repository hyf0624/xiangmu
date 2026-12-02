import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 后端地址。默认连本机 8899；
// 别人只改前端样式时，用 API_TARGET 指到跑后端那台机器的 IP：
//   Windows:  set API_TARGET=http://192.168.1.23:8899 && npm run dev
//   Git Bash: API_TARGET=http://192.168.1.23:8899 npm run dev
const apiTarget = process.env.API_TARGET || 'http://localhost:8899'

export default defineConfig({
  plugins: [vue()],
  server: {
    // true = 监听 0.0.0.0，局域网里用你的 IP 也能打开（不只是 localhost）
    host: true,
    port: 5173,
    strictPort: true,
    proxy: {
      '/api': apiTarget
    }
  },
  build: {
    // 直接吐到后端资源目录，mvn package 时一起打进去
    outDir: '../backend/src/main/resources/static',
    emptyOutDir: true
  }
})
