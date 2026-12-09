<script setup lang="ts">
import { watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { KakaoSignupForm, takeReturnTo, usePendingKakaoSignup } from '@/features/auth'
import { ApiError, getErrorMessage } from '@/shared/api'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'

const router = useRouter()
const route = useRoute()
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

/** 가입을 마쳤거나 화면을 닫으면 원래 화면으로 간다. 닫으면 계정을 만들지 않는다 */
function leave() {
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
        <BaseButton variant="secondary" size="sm" @click="leave">닫기</BaseButton>
      </div>
      <KakaoSignupForm
        v-if="pending.data.value"
        :signup-attempt-id="pending.data.value"
        @signed-up="leave"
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
