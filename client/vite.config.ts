import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    // Прокси /api на локальный бэкенд — браузер работает с одним origin, CORS не нужен
    proxy: {
      '/api': 'http://localhost:8080',
    },
  },
})
