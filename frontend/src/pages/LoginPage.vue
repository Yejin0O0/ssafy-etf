<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router'

import { LoginForm } from '@/features/auth'
import AppLayout from '@/shared/components/AppLayout.vue'

const router = useRouter()
const route = useRoute()
const NAV = [{ to: '/community', label: '커뮤니티' }]

// 지금은 내 정보(/me)와 커뮤니티 목록(/community, 팔로잉 탭 MVP-C20) 복귀만 허용하는 임시 가드다.
// 서비스 안 경로 전체의 복귀와 sessionStorage 보관은
// .scratch/auth/issues/06-login-prompt-and-return.md, 비회원 투자 성향 결과 이전은 07에서 다룬다
const COMMUNITY_LIST = /^\/community(\?|$)/

// 돌아갈 곳이 없으면 랜딩(/)을 거치지 않고 ETF 목록으로 간다 (MVP-A03, ADR 0032)
function returnPath(returnTo: unknown): string {
  if (typeof returnTo !== 'string') return '/etfs'
  if (returnTo === '/me' || COMMUNITY_LIST.test(returnTo)) return returnTo
  return '/etfs'
}

function onLoggedIn() {
  router.replace(returnPath(route.query.returnTo))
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
