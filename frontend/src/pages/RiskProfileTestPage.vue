<script setup lang="ts">
import { useRouter } from 'vue-router'
import AppLayout from '@/shared/components/AppLayout.vue'
import {
  RiskProfileQuestionScreen,
  RiskProfileQuestionStep,
  RiskProfileSubmitFailure,
  RiskProfileTestStart,
  useRiskProfileTest,
} from '@/features/risk-profile'

// 투자 스타일 테스트 (MVP-T01~T04). 화면을 떠나면 시도를 버린다
const NAV = [{ to: '/community', label: '커뮤니티' }]
const router = useRouter()
const test = useRiskProfileTest()

// 비회원은 탭에 둔 결과를, 회원은 방금 덮어쓴 계정 결과를 본다 (routes.md /test/result)
async function submit() {
  const result = await test.submit()
  if (!result) return
  await router.push(
    result.resultId ? '/test/result' : { path: '/test/result', query: { view: 'account' } },
  )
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
