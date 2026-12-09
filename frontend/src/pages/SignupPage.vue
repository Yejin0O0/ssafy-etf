<script setup lang="ts">
import { useRoute, useRouter } from 'vue-router'

import { allowedReturnPath, SignupForm } from '@/features/auth'
import AppLayout from '@/shared/components/AppLayout.vue'

const router = useRouter()
const route = useRoute()

const NAV = [{ to: '/community', label: '커뮤니티' }]

// 가입 뒤 시작한 화면으로 돌아간다. 없으면 ETF 목록으로 간다(랜딩은 거치지 않는다, ADR 0032).
// 비회원 테스트 결과 옮기기(MVP-T12)는 .scratch/auth/issues/07-guest-test-result-transfer.md에서 더한다
function onSignedUp() {
  router.replace(allowedReturnPath(route.query.returnTo) ?? '/etfs')
}
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <div class="mx-auto grid w-full max-w-md gap-6">
      <h1 class="text-24 font-black tracking-tighter text-ink desktop:text-30">
        이메일로 가입하기
      </h1>
      <SignupForm @signed-up="onSignedUp" />
    </div>
  </AppLayout>
</template>
