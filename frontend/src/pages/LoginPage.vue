<script setup lang="ts">
import { computed, onMounted, onUnmounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import {
  afterLoginPath,
  allowedReturnPath,
  LoginForm,
  loginNoticeMessage,
  storeReturnTo,
  takeReturnTo,
} from '@/features/auth'
import { askGuestResultTransfer } from '@/features/risk-profile'
import { ApiError, getErrorMessage } from '@/shared/api'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import { isMemberOnly } from '@/router/memberOnly'

const router = useRouter()
const route = useRoute()
let hasLeft = false
onUnmounted(() => {
  hasLeft = true
})
const NAV = [{ to: '/community', label: '커뮤니티' }]

const returnToQuery = computed(() => allowedReturnPath(route.query.returnTo) ?? undefined)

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

// 비밀번호 재설정 뒤 등 다른 화면이 넘긴 안내 (MVP-A04)
const notice = computed(() => loginNoticeMessage(route.query.notice))

/** 보관한 돌아갈 곳을 지우고 `to`로 간다. 로그인 성공과 닫기가 갈 곳을 정해 넘긴다 */
function leave(to: string) {
  takeReturnTo()
  router.replace(to)
}

/** 비회원 테스트 결과를 계정에 저장할지 고른 뒤 원래 화면으로 간다 (MVP-A03, MVP-T12 보충) */
async function onLoggedIn() {
  const to = afterLoginPath(returnToQuery.value)
  await askGuestResultTransfer()
  // 기다리는 동안 다른 화면으로 옮겨 갔으면(계정 전환 등) 그 화면을 덮지 않는다
  if (!hasLeft) leave(to)
}

/** 로그인하지 않고 닫는다. 회원 화면(`/me`, 커뮤니티 팔로잉 탭)으로 돌아가면 다시 로그인 화면으로 오므로 랜딩으로 간다 */
function close() {
  const target = returnToQuery.value
  leave(target && !isMemberOnly(router.resolve(target)) ? target : '/')
}
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <div class="mx-auto grid w-full max-w-md gap-6">
      <div class="flex items-center justify-between gap-4">
        <h1 class="text-24 font-black tracking-tighter text-ink desktop:text-30">로그인</h1>
        <BaseButton variant="secondary" size="sm" @click="close">닫기</BaseButton>
      </div>
      <p v-if="notice" role="status" class="text-13 font-semibold text-ink-label">{{ notice }}</p>
      <p v-if="kakaoFailedMessage" role="alert" class="text-13 font-semibold text-caution">
        {{ kakaoFailedMessage }}
      </p>
      <LoginForm
        :return-to="returnToQuery"
        @logged-in="onLoggedIn"
        @kakao-start="storeReturnTo(route.query.returnTo)"
      />
    </div>
  </AppLayout>
</template>
