<script setup lang="ts">
import { onUnmounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import {
  afterLoginPath,
  KakaoSignupForm,
  takeReturnTo,
  usePendingKakaoSignup,
} from '@/features/auth'
import { askGuestResultTransfer } from '@/features/risk-profile'
import { ApiError, getErrorMessage } from '@/shared/api'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'

const router = useRouter()
const route = useRoute()
let hasLeft = false
onUnmounted(() => {
  hasLeft = true
})
const attemptId = typeof route.query.attemptId === 'string' ? route.query.attemptId : ''
const pending = usePendingKakaoSignup(attemptId)

const NAV = [{ to: '/community', label: '커뮤니티' }]

const isExpired = (error: unknown) =>
  error instanceof ApiError && error.code === 'AUTH_KAKAO_SIGNUP_EXPIRED'

// 보관한 회원번호가 없거나 만료되면 카카오 로그인부터 다시 한다. 돌아갈 곳은 로그인 화면이 이어받는다
function toLogin() {
  router.replace('/login')
}

watch(
  () => pending.error.value,
  (error) => {
    if (isExpired(error)) toLogin()
  },
  { immediate: true },
)

/** 가입을 마치면 비회원 테스트 결과를 계정에 저장할지 고른 뒤 원래 화면으로 간다(MVP-A03, MVP-T12 보충) */
async function onSignedUp() {
  const to = afterLoginPath(takeReturnTo())
  await askGuestResultTransfer()
  // 기다리는 동안 다른 화면으로 옮겨 갔으면(계정 전환 등) 그 화면을 덮지 않는다
  if (!hasLeft) router.replace(to)
}

/** 닫으면 계정을 만들지 않고 원래 화면으로 간다. 돌아갈 곳이 없으면 랜딩으로 간다 */
function close() {
  router.replace(takeReturnTo() ?? '/')
}
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <div class="mx-auto grid w-full max-w-md gap-6">
      <div class="flex items-center justify-between gap-4">
        <h1 class="text-24 font-black tracking-tighter text-ink desktop:text-30">
          카카오로 가입하기
        </h1>
        <BaseButton variant="secondary" size="sm" @click="close">닫기</BaseButton>
      </div>
      <KakaoSignupForm
        v-if="pending.data.value"
        :signup-attempt-id="pending.data.value"
        @signed-up="onSignedUp"
        @expired="toLogin"
      />
      <BaseErrorState
        v-else-if="pending.error.value && !isExpired(pending.error.value)"
        :message="getErrorMessage(pending.error.value)"
        @retry="pending.refetch()"
      />
    </div>
  </AppLayout>
</template>
