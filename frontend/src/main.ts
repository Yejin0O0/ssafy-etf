import './assets/main.css'

import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { VueQueryPlugin } from '@tanstack/vue-query'

import App from './App.vue'
import { appHeader } from './appHeader'
import router from './router'
import { configureAuth, createQueryClient, syncQueriesWithAuth } from './shared/api'
import { useAuthStore } from './features/auth'

const app = createApp(App)

// 조회 오류는 QueryCache, 그 밖의 처리되지 않은 오류는 여기서만 기록한다 (FE 컨벤션 8절)
app.config.errorHandler = (error) => {
  console.error(error)
}

const pinia = createPinia()
app.use(pinia)
const authStore = useAuthStore(pinia)
configureAuth({
  getAccessToken: () => authStore.accessToken,
  getGeneration: () => authStore.generation,
  refresh: () => authStore.refresh(),
  onAuthFailure: () => authStore.clearAfterAuthFailure(),
})
// 새로고침해도 공유 Refresh 쿠키로 로그인을 복원한다. 라우터 가드는 이 복원을 기다린다 (인증 설계 04 공통 3)
void authStore.restore()
app.use(router)
const queryClient = createQueryClient()
// 인증 세대가 바뀌면 이전 인증의 조회를 지우고, 화면이 보고 있는 조회는 새 인증으로 다시 부른다
syncQueriesWithAuth(queryClient, {
  generation: () => authStore.generation,
  isLoggedIn: () => authStore.isLoggedIn,
})
app.use(VueQueryPlugin, { queryClient })
// 전역 헤더의 검색창·계정 영역을 AppLayout에 넘긴다 (shared는 features를 import하지 않는다)
app.use(appHeader)

app.mount('#app')
