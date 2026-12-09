<script setup lang="ts">
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'

import { takeReturnTo, useAuthStore } from '@/features/auth'
import { isRequestCanceled } from '@/shared/api'
import AppLayout from '@/shared/components/AppLayout.vue'

// 카카오 로그인 뒤 BE가 Refresh 쿠키를 주고 보내는 화면 (인증 설계 04).
// 비회원 투자 성향 결과 이전(MVP-T12)은 .scratch/auth/issues/07-guest-test-result-transfer.md에서 더한다
const router = useRouter()
const authStore = useAuthStore()
const NAV = [{ to: '/community', label: '커뮤니티' }]

onMounted(async () => {
  try {
    // 로그인한 계정이 바뀌었으므로 다른 탭에도 알린다
    authStore.setAccessToken(await authStore.refresh())
  } catch (error) {
    if (!isRequestCanceled(error)) {
      await router.replace('/login?error=AUTH_OAUTH_FAILED')
      return
    }
  }
  await router.replace(takeReturnTo() ?? '/')
})
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <p role="status" class="text-center text-15 text-ink-label">로그인하고 있어요…</p>
  </AppLayout>
</template>
