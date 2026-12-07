import { fileURLToPath, URL } from 'node:url'

import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import tailwindcss from '@tailwindcss/vite'
import vueDevTools from 'vite-plugin-vue-devtools'

// 로컬 BE 주소. 프록시 설정은 이 파일에서만 관리한다 (ADR 0017)
const backend = 'http://localhost:8080'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue(), tailwindcss(), vueDevTools()],
  resolve: {
    alias: {
      '@': fileURLToPath(new URL('./src', import.meta.url)),
    },
  },
  server: {
    proxy: {
      // API와 공유 링크(/share/{code}, MVP-T09)는 BE로 넘긴다. FE 공유 화면 /test/shared/{code}는 Vite가 맡는다
      '/api': backend,
      '/share': backend,
    },
  },
})
