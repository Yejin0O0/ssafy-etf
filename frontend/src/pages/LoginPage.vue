<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router'

import { LoginForm } from '@/features/auth'
import AppLayout from '@/shared/components/AppLayout.vue'

const router = useRouter()
const route = useRoute()
const NAV = [{ to: '/community', label: '커뮤니티' }]

// 원래 화면 복귀·비회원 투자 성향 결과 이전은 후속 작업에서 다룬다
function onLoggedIn() {
  router.replace(route.query.returnTo === '/me' ? '/me' : '/')
}
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <div class="mx-auto grid w-full max-w-md gap-6">
      <h1 class="text-24 font-black tracking-tighter text-ink desktop:text-30">로그인</h1>
      <LoginForm @logged-in="onLoggedIn" />
    </div>
  </AppLayout>
</template>
