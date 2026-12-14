<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  authPagePath,
  deferAccountSwitchNavigationForTestSubmission,
  useAuthStore,
} from '@/features/auth'
import { ApiError, isRequestCanceled, MemberAuthLostError, NetworkError } from '@/shared/api'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import {
  rememberMemberSubmission,
  takeMemberSubmission,
  RiskProfileLoginChoice,
  RiskProfileQuestionScreen,
  RiskProfileQuestionStep,
  RiskProfileSubmitFailure,
  RiskProfileSubmitLoading,
  dropResultReached,
  handOffResultReached,
  type RiskProfileResult,
  readSubmitEntry,
  RiskProfileTestStart,
  savePausedAttempt,
  takePausedAttempt,
  useLostLogin,
  useMyRiskProfileResult,
  useRiskProfileTest,
} from '@/features/risk-profile'

// 투자 스타일 테스트 (MVP-T01~T04). 화면을 떠나면 시도를 버린다.
// 예외로 로그인이 지워져 [로그인 후 진행]을 고른 시도는 탭에 남겼다가 돌아오면 이어간다 (#190).
// 공유 화면에서 온 시작(?entry=share&ref=…)은 진입 경로 share로 제출한다 (MVP-T09·T10)
const NAV = [{ to: '/community', label: '커뮤니티' }]
const route = useRoute()
const router = useRouter()
const test = useRiskProfileTest(() => readSubmitEntry(route.query))
const auth = useAuthStore()

// 받은 결과. 로딩 화면이 세 기준을 보여 준 뒤 결과 화면으로 간다
const received = ref<RiskProfileResult | null>(null)
let receivedGeneration = auth.generation
const confirmationGeneration = ref<number | null>(null)

// 거절된 회원 제출을 다시 확인하는 동안(복원과 현재 계정 저장 확인) 이 화면에 한해 계정 전환 이동을 미룬다 (#194)
let resumeNavigation: (() => void) | null = null
function holdAccountSwitchNavigation() {
  resumeNavigation ??= deferAccountSwitchNavigationForTestSubmission()
}
function releaseAccountSwitchNavigation() {
  resumeNavigation?.()
  resumeNavigation = null
}
watch(confirmationGeneration, (generation) => {
  if (generation === null) releaseAccountSwitchNavigation()
})

async function send(options: { asGuest?: boolean; memberAuthGeneration?: number } = {}) {
  const memberId = auth.memberId
  const startPath = route.fullPath
  let result: RiskProfileResult | null
  try {
    result = await test.submit(options)
  } catch (error) {
    if (!(error instanceof MemberAuthLostError)) throw error
    holdAccountSwitchNavigation()
    let restored = false
    try {
      restored = await ensureMember()
    } finally {
      // 다른 계정이라 저장 확인을 띄울 때만 유예를 이어 간다
      const confirming =
        !hasUnmounted &&
        route.fullPath === startPath &&
        auth.isLoggedIn &&
        !(restored && memberId && memberId === auth.memberId)
      if (!confirming) releaseAccountSwitchNavigation()
    }
    if (hasUnmounted || route.fullPath !== startPath) return
    if (!auth.isLoggedIn) {
      loginChoice.value = 'submit'
      return
    }
    if (restored && memberId && memberId === auth.memberId) {
      await send({ memberAuthGeneration: auth.generation })
    } else {
      confirmationGeneration.value = auth.generation
    }
    return
  }
  receivedGeneration = auth.generation
  received.value = result
}

/** 로그인돼 있으면 확인한 세대로만 보낸다 (#194) */
function sendAsMember() {
  return send(
    auth.isLoggedIn && !test.isGuestAttempt() ? { memberAuthGeneration: auth.generation } : {},
  )
}

async function confirmMemberSubmission() {
  if (confirmationGeneration.value === null) return
  if (!auth.isLoggedIn) {
    confirmationGeneration.value = null
    loginChoice.value = 'submit'
    return
  }
  if (confirmationGeneration.value !== auth.generation) {
    confirmationGeneration.value = auth.generation
    return
  }
  confirmationGeneration.value = null
  await send({ memberAuthGeneration: auth.generation })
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

// 이 화면에서 로그인이 지워진 회원은 [시작하기]·[결과 보기]·[다시 보내기] 전에 복원을 먼저 시도한다 (#153, #190).
// 복원하지 못하면 사용자가 고르기 전에는 비회원으로 시작하거나 제출하지 않는다
const lostLogin = useLostLogin()
const isRestoring = ref(false)
/** 어디서 로그인할지 비회원으로 할지 고르는 중인가. start: 시작 화면, submit: 제출 */
const loginChoice = ref<'start' | 'submit' | null>(null)
const pauseFailed = ref(false)
const continuesAsGuest = ref(false)

// 로그인하러 떠났다 돌아온 시도는 같은 시도로 이어간다. 로그인하지 않았으면 몰래 비회원으로 제출하지 않는다 (#190)
// 이미 로그인한 채 돌아왔거나, 남긴 시도를 버리고 새로 시작했으면 해당하지 않는다
const paused = takePausedAttempt()
if (paused) test.resume(paused)
const needsMember = ref(paused !== null && !auth.isLoggedIn)
const resumedAttemptId = paused?.attemptId ?? null
const mustNotSubmitAsGuest = () =>
  lostLogin.value || (needsMember.value && test.attemptId.value === resumedAttemptId)

watch(
  () => auth.isLoggedIn,
  (loggedIn) => {
    if (!loggedIn) return
    loginChoice.value = null
    pauseFailed.value = false
    continuesAsGuest.value = false
    needsMember.value = false
  },
)

let hasUnmounted = false
onBeforeUnmount(() => {
  hasUnmounted = true
  releaseAccountSwitchNavigation()
})

/**
 * 지워진 로그인을 복원한다. restored: 회원으로 이어간다. choose: 로그인할지 비회원으로 할지 고르게 한다.
 * stale: 그 사이 화면을 떠났거나, 다른 로그인·로그아웃으로 복원이 취소됐다. 바뀐 상태를 따르고 다시 누르게 둔다
 */
async function restoreLogin(): Promise<'restored' | 'choose' | 'stale'> {
  const startPath = route.fullPath
  const isStale = () => hasUnmounted || route.fullPath !== startPath
  isRestoring.value = true
  try {
    await auth.refresh()
    return isStale() ? 'stale' : 'restored'
  } catch (error) {
    if (isStale() || isRequestCanceled(error) || auth.isLoggedIn) return 'stale'
    // 로그인 끝남(401)·통신 오류는 예상한 실패다. 그 밖의 오류만 남기고 둘 다 고를 수 있게 안내한다
    if (!(error instanceof ApiError) && !(error instanceof NetworkError)) console.error(error)
    return 'choose'
  } finally {
    isRestoring.value = false
  }
}

async function start() {
  if (isRestoring.value) return
  if (lostLogin.value && !continuesAsGuest.value) {
    const outcome = await restoreLogin()
    if (outcome === 'choose') loginChoice.value = 'start'
    if (outcome !== 'restored') return
  }
  test.start({ asGuest: continuesAsGuest.value })
}

// [결과 보기]·[다시 보내기]. 비회원을 고른 시도는 로그인 상태를 보지 않는다
async function submit() {
  if (isRestoring.value) return
  if (!test.isGuestAttempt() && mustNotSubmitAsGuest()) {
    if (await ensureMember()) await send({ memberAuthGeneration: auth.generation })
    return
  }
  await sendAsMember()
}

/**
 * 회원으로 제출할 수 있는지 확인한다. 로그인이 없으면 복원을 시도하고, 실패하면 고르기 안내를 띄운다.
 * false: 고르기 안내를 띄웠거나 화면을 떠났거나 복원이 취소됐다. 보내지 않는다
 */
async function ensureMember(): Promise<boolean> {
  // 카카오 로그인 뒤처럼 앱을 새로 띄웠으면 시작 복원이 끝나야 로그인 여부를 안다
  isRestoring.value = true
  await auth.whenRestored().finally(() => (isRestoring.value = false))
  if (hasUnmounted) return false
  if (auth.isLoggedIn) return true
  const outcome = await restoreLogin()
  if (outcome === 'choose') loginChoice.value = 'submit'
  return outcome === 'restored'
}

// 제출에서 고른 로그인은 이 시도를 탭에 남겨, 로그인하고 돌아오면 이어간다 (#190)
function loginToContinue() {
  if (loginChoice.value === 'submit') {
    const attempt = test.pause()
    if (!attempt) {
      pauseFailed.value = true
      return
    }
    try {
      savePausedAttempt(attempt)
    } catch (error) {
      console.error(error)
      pauseFailed.value = true
      return
    }
    pauseFailed.value = false
  }
  void router.push(authPagePath('/login', route.fullPath))
}

function continueAsGuest() {
  const choice = loginChoice.value
  if (!choice) return
  loginChoice.value = null
  pauseFailed.value = false
  if (choice === 'submit') {
    void send({ asGuest: true })
    return
  }
  continuesAsGuest.value = true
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
      :needs-login-choice="loginChoice === 'start'"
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
    <div v-if="step === 'resumeLoadFailed'" class="mx-auto mt-16 max-w-xl">
      <p role="alert" class="mb-4 text-ink-body">문항을 불러오지 못했어요. 답변은 남아 있어요.</p>
      <BaseButton @click="test.retryQuestions()">문항 다시 불러오기</BaseButton>
    </div>
    <div
      v-else-if="confirmationGeneration !== null"
      class="mx-auto mt-16 max-w-xl rounded-xl border border-line p-5"
    >
      <p role="alert" class="text-14 text-ink-body">
        제출 전에 로그인 상태가 바뀌었어요. 답변은 남아 있어요. 현재 로그인한 계정에 결과를
        저장할까요?
      </p>
      <BaseButton class="mt-4" @click="confirmMemberSubmission">현재 계정에 저장</BaseButton>
    </div>
    <RiskProfileLoginChoice
      v-else-if="loginChoice === 'submit'"
      class="mx-auto mt-16 max-w-xl"
      :pause-failed="pauseFailed"
      @login="loginToContinue"
      @continue-as-guest="continueAsGuest"
    />
    <RiskProfileQuestionStep
      v-else-if="step === 'question' && current"
      :question="current"
      :number="index + 1"
      :total="items.length"
      :selected-option-id="answers[current.questionId]"
      :can-go-back="index > 0"
      :is-last="isLast"
      :can-submit="isComplete && !isRestoring"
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
