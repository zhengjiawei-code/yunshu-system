import { fileURLToPath, URL } from 'node:url'
import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import Components from 'unplugin-vue-components/vite'
import { ElementPlusResolver } from 'unplugin-vue-components/resolvers'

export default defineConfig({
  plugins: [
    vue(),
    // Element Plus 组件按需引入：移除全量 app.use(ElementPlus)，降低入口包体
    Components({
      resolvers: [ElementPlusResolver({ directives: true })],
      // 项目既有模板大量使用宽松的 row 类型，生成 dts 会让 vue-tsc 全量严格校验而引入无关改动
      dts: false
    })
  ],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url))
    }
  },
  build: {
    rollupOptions: {
      output: {
        manualChunks(id) {
          if (!id.includes('node_modules')) return
          // 图标包不并入 element-plus 公共块：仅图标选择器动态加载全量图标
          if (id.includes('@element-plus/icons-vue')) return
          if (id.includes('element-plus')) return 'element-plus'
          if (id.includes('vue-router') || id.includes('pinia') || id.includes('/vue/')) return 'vue-vendor'
          return 'vendor'
        }
      }
    }
  },
  server: {
    // yunshu 专用端口：luohuo 占用 5173，后端占用 8000
    host: '0.0.0.0',
    port: 5180,
    // 固定端口：被占用时直接报错，不自动漂移到其他端口
    strictPort: true,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8090',
        changeOrigin: true
      }
    }
  },
  preview: {
    host: '0.0.0.0',
    port: 5181,
    strictPort: true
  }
})
