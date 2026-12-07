import { mergeConfig } from 'vite'
import viteConfig from './vite.config.js'

const backendOrigin = process.env.PLAYWRIGHT_BACKEND_ORIGIN || 'http://127.0.0.1:8080'

export default mergeConfig(viteConfig, {
  server: {
    port: 5174,
    strictPort: true,
    proxy: {
      '/api': { target: backendOrigin, changeOrigin: true },
    },
  },
})
