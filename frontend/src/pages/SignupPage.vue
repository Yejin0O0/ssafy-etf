<script setup lang="ts">
import { onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { afterLoginPath, SignupForm } from '@/features/auth'
import { askGuestResultTransfer } from '@/features/risk-profile'
import AppLayout from '@/shared/components/AppLayout.vue'

const router = useRouter()
const route = useRoute()
let hasLeft = false
onUnmounted(() => {
  hasLeft = true
})

const NAV = [{ to: '/community', label: '커뮤니티' }]

// 가입하면 로그인 상태가 된다. 비회원 테스트 결과를 계정에 저장할지 고른 뒤 시작한 화면으로 돌아간다(MVP-A03, MVP-T12 보충)
async function onSignedUp() {
  const to = afterLoginPath(route.query.returnTo)
  await askGuestResultTransfer()
  // 기다리는 동안 다른 화면으로 옮겨 갔으면(계정 전환 등) 그 화면을 덮지 않는다
  if (!hasLeft) router.replace(to)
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
