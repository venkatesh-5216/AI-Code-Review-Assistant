import { defineConfig, loadEnv } from 'vite'
import tailwindcss from '@tailwindcss/vite'

export default defineConfig(({ mode }) => ({
  plugins: [tailwindcss()],
  server: { proxy: { '/api': loadEnv(mode, '.', 'CODELENS_PROXY_').CODELENS_PROXY_TARGET || 'http://127.0.0.1:8081' } },
}))
