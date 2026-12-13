<script setup lang="ts">
import { onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { afterLoginPath, takeReturnTo, useKakaoLogin } from '@/features/auth'
import { askGuestResultTransfer } from '@/features/risk-profile'
import { ApiError, isRequestCanceled } from '@/shared/api'
import AppLayout from '@/shared/components/AppLayout.vue'

// 카카오 로그인 뒤 BE가 로그인용 쿠키를 주고 보내는 화면. 여기서 토큰을 받는다 (인증 설계 04).
// 로그인하면 비회원 투자 성향 결과를 계정에 저장할지 고른 뒤 돌아간다 (MVP-A03, MVP-T12 보충)
const router = useRouter()
const route = useRoute()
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
    const attemptId = route.query.attemptId
    if (typeof attemptId !== 'string' || !attemptId) throw new Error('Missing login attempt')
    await login.mutateAsync(attemptId)
  } catch (error) {
    if (!isRequestCanceled(error)) {
      if (!hasLeft) {
        const code =
          error instanceof ApiError && error.code === 'AUTH_KAKAO_UNSUPPORTED_BROWSER'
            ? error.code
            : 'AUTH_OAUTH_FAILED'
        const query = new URLSearchParams({ error: code })
        if (returnTo) query.set('returnTo', returnTo)
        await router.replace(`/login?${query}`)
      }
      return
    }
  }
  if (hasLeft) return
  await askGuestResultTransfer()
  if (!hasLeft) await router.replace(afterLoginPath(returnTo))
})
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <p role="status" class="text-center text-15 text-ink-label">로그인하고 있어요…</p>
  </AppLayout>
</template>
