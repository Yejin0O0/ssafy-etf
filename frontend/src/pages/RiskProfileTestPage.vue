<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { authPagePath, useAuthStore } from '@/features/auth'
import { ApiError, isRequestCanceled, NetworkError } from '@/shared/api'
import AppLayout from '@/shared/components/AppLayout.vue'
import {
  rememberMemberSubmission,
  takeMemberSubmission,
  RiskProfileQuestionScreen,
  RiskProfileQuestionStep,
  RiskProfileSubmitFailure,
  RiskProfileSubmitLoading,
  dropResultReached,
  handOffResultReached,
  type RiskProfileResult,
  readSubmitEntry,
  RiskProfileTestStart,
  useLostLogin,
  useMyRiskProfileResult,
  useRiskProfileTest,
} from '@/features/risk-profile'

// 투자 스타일 테스트 (MVP-T01~T04). 화면을 떠나면 시도를 버린다.
// 공유 화면에서 온 시작(?entry=share&ref=…)은 진입 경로 share로 제출한다 (MVP-T09·T10)
const NAV = [{ to: '/community', label: '커뮤니티' }]
const route = useRoute()
const router = useRouter()
const test = useRiskProfileTest(() => readSubmitEntry(route.query))
const auth = useAuthStore()

// 받은 결과. 로딩 화면이 세 기준을 보여 준 뒤 결과 화면으로 간다
const received = ref<RiskProfileResult | null>(null)
let receivedGeneration = auth.generation

async function submit() {
  const result = await test.submit()
  receivedGeneration = auth.generation
  received.value = result
}

// 비회원은 탭 결과를, 회원은 같은 로그인에서 받은 제출 응답을 본다 (MVP-T04).
// 결과 도달은 이 시도 ID를 넘겨받은 결과 페이지가 결과를 그릴 때 남긴다 (MVP-T11)
async function showResult() {
  const result = received.value
  const attemptId = test.attemptId.value
  if (!result || !attemptId) return
  const carrySubmission =
    !result.resultId && auth.isLoggedIn && auth.generation === receivedGeneration
  if (carrySubmission) rememberMemberSubmission(result, receivedGeneration)
  handOffResultReached(attemptId)
  const failure = await router
    .push(
      result.resultId
        ? '/test/result'
        : {
            path: '/test/result',
            query: { view: 'account', ...(carrySubmission ? { submitted: '1' } : {}) },
          },
    )
    .catch((error: unknown) => error)
  if (failure || router.currentRoute.value.path !== '/test/result') {
    if (carrySubmission) takeMemberSubmission(receivedGeneration)
    dropResultReached()
  }
  // 이동하지 못하면 로딩을 걷어 마지막 문항으로 돌아간다. 다시 보내면 같은 결과가 온다
  if (failure) {
    console.error(failure)
    received.value = null
  }
}
// 시작 화면에서만 계정 결과가 있는지 본다. 결과 없음(404)은 버튼을 숨길 뿐 안내하지 않는다 (MVP-T06)
const myResult = useMyRiskProfileResult(computed(() => test.step.value === 'start'))
const hasAccountResult = computed(() => myResult.data.value != null)

// 이 화면에서 로그인이 지워진 회원은 [시작하기] 전에 복원을 먼저 시도한다 (#153).
// 복원하지 못하면 사용자가 고르기 전에는 비회원으로 시작하지 않는다
const lostLogin = useLostLogin()
const isRestoring = ref(false)
const needsLoginChoice = ref(false)
const continuesAsGuest = ref(false)
watch(
  () => auth.isLoggedIn,
  (loggedIn) => {
    if (!loggedIn) return
    needsLoginChoice.value = false
    continuesAsGuest.value = false
  },
)

let hasUnmounted = false
onBeforeUnmount(() => {
  hasUnmounted = true
})

async function start() {
  if (isRestoring.value) return
  if (lostLogin.value && !continuesAsGuest.value) {
    const startPath = route.fullPath
    isRestoring.value = true
    try {
      await auth.refresh()
      if (hasUnmounted || route.fullPath !== startPath) return
    } catch (error) {
      if (hasUnmounted || route.fullPath !== startPath) return
      // 그 사이 로그인·로그아웃으로 복원이 취소됐으면 바뀐 로그인 상태를 따르고, 다시 누르게 둔다
      if (isRequestCanceled(error) || auth.isLoggedIn) return
      // 로그인 끝남(401)·통신 오류는 예상한 실패다. 그 밖의 오류만 남기고 둘 다 고를 수 있게 안내한다
      if (!(error instanceof ApiError) && !(error instanceof NetworkError)) console.error(error)
      needsLoginChoice.value = true
      return
    } finally {
      isRestoring.value = false
    }
  }
  test.start({ asGuest: continuesAsGuest.value })
}

function loginToContinue() {
  void router.push(authPagePath('/login', route.fullPath))
}

function continueAsGuest() {
  if (!needsLoginChoice.value) return
  continuesAsGuest.value = true
  needsLoginChoice.value = false
  test.start({ asGuest: true })
}

const { step, startError, items, index, current, isLast, answers, isComplete, submitFailure } = test
</script>

<template>
  <AppLayout v-if="step === 'start' || step === 'loading'" :nav="NAV" fill>
    <RiskProfileTestStart
      :is-loading="step === 'loading' || isRestoring"
      :error-message="startError"
      :has-account-result="hasAccountResult"
      :needs-login-choice="needsLoginChoice"
      @start="start"
      @login="loginToContinue"
      @continue-as-guest="continueAsGuest"
    />
  </AppLayout>

  <RiskProfileSubmitLoading
    v-else-if="step === 'submitting' || received"
    :result="received"
    @done="showResult"
  />

  <RiskProfileQuestionScreen v-else>
    <RiskProfileQuestionStep
      v-if="step === 'question' && current"
      :question="current"
      :number="index + 1"
      :total="items.length"
      :selected-option-id="answers[current.questionId]"
      :can-go-back="index > 0"
      :is-last="isLast"
      :can-submit="isComplete"
      @choose="test.choose"
      @back="test.back"
      @submit="submit"
    />
    <RiskProfileSubmitFailure
      v-else-if="step === 'submitFailed' && submitFailure"
      :failure="submitFailure"
      @resend="submit"
      @restart="test.restart"
    />
  </RiskProfileQuestionScreen>
</template>
