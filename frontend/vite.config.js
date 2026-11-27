import {defineConfig} from 'vite'
import vue from '@vitejs/plugin-vue'
import {fileURLToPath, URL} from 'node:url'

export default defineConfig({
  plugins: [vue()],
  cacheDir: '../.vite-cache',
  resolve: {
    alias: {'@': fileURLToPath(new URL('./src', import.meta.url))}
  },
  // 沙箱环境禁止子进程管道（esbuild 服务无法启动），因此关闭依赖 esbuild 的
  // 压缩与配置打包能力；产物略大，但对课程演示完全够用。
  build: {
    minify: false,
    cssMinify: false,
    target: 'es2020'
  },
  esbuild: {
    jsx: 'preserve'
  },
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true
      }
    }
  }
})
