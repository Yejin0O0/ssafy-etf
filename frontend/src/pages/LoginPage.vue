<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { allowedReturnPath, LoginForm, storeReturnTo, takeReturnTo } from '@/features/auth'
import { ApiError, getErrorMessage } from '@/shared/api'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseButton from '@/shared/components/BaseButton.vue'

const router = useRouter()
const route = useRoute()
const NAV = [{ to: '/community', label: '커뮤니티' }]

const returnToQuery = computed(() => allowedReturnPath(route.query.returnTo) ?? undefined)

// 비회원 투자 성향 결과 이전은 .scratch/auth/issues/07-guest-test-result-transfer.md에서 다룬다
const returnPath = (fallback: string) => allowedReturnPath(route.query.returnTo) ?? fallback

// 카카오에서 취소·실패로 돌아오면 보관한 복귀 주소를 되살린다
onMounted(() => {
  const stored = takeReturnTo()
  if (stored && route.query.returnTo === undefined) {
    router.replace({ query: { ...route.query, returnTo: stored } })
  }
})

// 취소한 경우는 BE가 오류 코드 없이 보내므로 안내하지 않는다 (MVP-A03)
const kakaoFailedMessage = computed(() =>
  route.query.error === 'AUTH_OAUTH_FAILED' ||
  route.query.error === 'AUTH_KAKAO_UNSUPPORTED_BROWSER'
    ? getErrorMessage(new ApiError(0, route.query.error, []))
    : '',
)

/** 로그인에 성공했거나 화면을 닫으면 원래 화면으로 간다 */
function leave(fallback: string) {
  takeReturnTo()
  router.replace(returnPath(fallback))
}
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <div class="mx-auto grid w-full max-w-md gap-6">
      <div class="flex items-center justify-between gap-4">
        <h1 class="text-24 font-black tracking-tighter text-ink desktop:text-30">로그인</h1>
        <BaseButton variant="secondary" size="sm" @click="leave('/')">닫기</BaseButton>
      </div>
      <p v-if="kakaoFailedMessage" role="alert" class="text-13 font-semibold text-caution">
        {{ kakaoFailedMessage }}
      </p>
      <LoginForm
        :return-to="returnToQuery"
        @logged-in="leave('/etfs')"
        @kakao-start="storeReturnTo(route.query.returnTo)"
      />
    </div>
  </AppLayout>
</template>
