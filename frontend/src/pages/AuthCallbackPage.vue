<script setup lang="ts">
import { onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'

import { takeReturnTo, useKakaoLogin } from '@/features/auth'
import { isRequestCanceled } from '@/shared/api'
import AppLayout from '@/shared/components/AppLayout.vue'

// 카카오 로그인 뒤 BE가 로그인용 쿠키를 주고 보내는 화면. 여기서 토큰을 받는다 (인증 설계 04).
// 비회원 투자 성향 결과 이전(MVP-T12)은 .scratch/auth/issues/07-guest-test-result-transfer.md에서 더한다
const router = useRouter()
const login = useKakaoLogin()
const NAV = [{ to: '/community', label: '커뮤니티' }]

// 응답 전에 다른 화면으로 갔으면 그 화면을 덮지 않는다
let hasLeft = false
onUnmounted(() => {
  hasLeft = true
})

onMounted(async () => {
  const returnTo = takeReturnTo()
  try {
    await login.mutateAsync()
  } catch (error) {
    if (!isRequestCanceled(error)) {
      if (!hasLeft) {
        const query = new URLSearchParams({ error: 'AUTH_OAUTH_FAILED' })
        if (returnTo) query.set('returnTo', returnTo)
        await router.replace(`/login?${query}`)
      }
      return
    }
  }
  if (!hasLeft) await router.replace(returnTo ?? '/')
})
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <p role="status" class="text-center text-15 text-ink-label">로그인하고 있어요…</p>
  </AppLayout>
</template>
