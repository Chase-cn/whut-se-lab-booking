import {build} from 'vite'
import vue from '@vitejs/plugin-vue'
import {fileURLToPath} from 'node:url'

// 直接以编程方式构建：跳过 vite 用 esbuild 打包配置文件这一步
// （当前沙箱禁止子进程管道，esbuild 服务无法启动）。
await build({
  root: fileURLToPath(new URL('.', import.meta.url)),
  configFile: false,
  cacheDir: '../.vite-cache',
  plugins: [vue()],
  build: {
    outDir: 'dist',
    emptyOutDir: true,
    minify: false,
    cssMinify: false,
    target: 'es2020'
  },
  logLevel: 'info'
})
