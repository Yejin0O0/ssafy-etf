import './assets/main.css'

import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { VueQueryPlugin } from '@tanstack/vue-query'

import App from './App.vue'
import router from './router'
import { createQueryClient } from './shared/api'

const app = createApp(App)

// 조회 오류는 QueryCache, 그 밖의 처리되지 않은 오류는 여기서만 기록한다 (FE 컨벤션 8절)
app.config.errorHandler = (error) => {
  console.error(error)
}

app.use(createPinia())
app.use(router)
app.use(VueQueryPlugin, { queryClient: createQueryClient() })

app.mount('#app')
