<script setup lang="ts">
import { computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { authPagePath, useAuthStore } from '@/features/auth'
import {
  dropResultReached,
  readGuestResult,
  readMemberResult,
  reportResultReached,
  RiskProfileQuestionScreen,
  RiskProfileResultView,
} from '@/features/risk-profile'

// 테스트 결과 페이지 (MVP-T05, routes.md /test/result). 문항 화면과 같은 틀을 쓴다(목업 결과 화면)
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

// view=account: 지금 로그인한 회원이 방금 받은 결과(메모리). 로그아웃·계정이 바뀌면 보여 주지 않는다.
// 쿼리 없음: 같은 탭에 둔 비회원 결과. 회원 계정 결과 다시 보기는 MVP-T06에서 붙인다
const result = computed(() => {
  if (route.query.view === 'account') {
    return auth.isLoggedIn ? readMemberResult(auth.generation) : null
  }
  return readGuestResult()
})

// 목업처럼 헤더에 로그인 자리를 둔다. 로그인하면 이 결과 화면으로 돌아온다
const account = computed(() =>
  auth.isLoggedIn
    ? { to: '/me', label: '내 정보' }
    : { to: authPagePath('/login', route.fullPath), label: '로그인' },
)

// 볼 결과가 없으면(처음부터 없거나 보는 중에 로그인 상태가 바뀌면) 시작 화면으로 보낸다
watch(
  result,
  (value) => {
    if (!value) void router.replace('/test')
  },
  { immediate: true },
)

// 테스트 화면에서 방금 넘어와 결과를 그렸을 때만 결과 도달을 남긴다 (MVP-T11 보충)
onMounted(() => (result.value ? reportResultReached() : dropResultReached()))
</script>

<template>
  <RiskProfileQuestionScreen exit-label="홈으로">
    <template #account>
      <RouterLink
        data-testid="header-account"
        :to="account.to"
        class="text-14 font-bold text-ink-label hover:text-brand"
        >{{ account.label }}</RouterLink
      >
    </template>
    <RiskProfileResultView v-if="result" :result="result" />
  </RiskProfileQuestionScreen>
</template>
