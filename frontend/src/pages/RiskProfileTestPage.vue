<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppLayout from '@/shared/components/AppLayout.vue'
import {
  RiskProfileQuestionScreen,
  RiskProfileQuestionStep,
  RiskProfileSubmitFailure,
  RiskProfileSubmitLoading,
  dropResultReached,
  handOffResultReached,
  type RiskProfileResult,
  readSubmitEntry,
  RiskProfileTestStart,
  useRiskProfileTest,
} from '@/features/risk-profile'

// 투자 스타일 테스트 (MVP-T01~T04). 화면을 떠나면 시도를 버린다.
// 공유 화면에서 온 시작(?entry=share&ref=…)은 진입 경로 share로 제출한다 (MVP-T09·T10)
const NAV = [{ to: '/community', label: '커뮤니티' }]
const route = useRoute()
const router = useRouter()
const test = useRiskProfileTest(() => readSubmitEntry(route.query))

// 받은 결과. 로딩 화면이 세 기준을 보여 준 뒤 결과 화면으로 간다
const received = ref<RiskProfileResult | null>(null)

async function submit() {
  received.value = await test.submit()
}

// 비회원은 탭에 둔 결과를, 회원은 방금 덮어쓴 계정 결과를 본다 (routes.md /test/result).
// 결과 도달은 이 시도 ID를 넘겨받은 결과 페이지가 결과를 그릴 때 남긴다 (MVP-T11)
async function showResult() {
  const result = received.value
  const attemptId = test.attemptId.value
  if (!result || !attemptId) return
  handOffResultReached(attemptId)
  const failure = await router
    .push(result.resultId ? '/test/result' : { path: '/test/result', query: { view: 'account' } })
    .catch((error: unknown) => error)
  // 이동하지 못하면 로딩을 걷어 마지막 문항으로 돌아간다. 다시 보내면 같은 결과가 온다
  if (failure) {
    console.error(failure)
    dropResultReached()
    received.value = null
  }
}
const { step, startError, items, index, current, isLast, answers, isComplete, submitFailure } = test
</script>

<template>
  <AppLayout v-if="step === 'start' || step === 'loading'" :nav="NAV" fill>
    <RiskProfileTestStart
      :is-loading="step === 'loading'"
      :error-message="startError"
      @start="test.start"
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
