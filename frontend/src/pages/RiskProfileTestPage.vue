<script setup lang="ts">
import AppLayout from '@/shared/components/AppLayout.vue'
import {
  RiskProfileQuestionScreen,
  RiskProfileQuestionStep,
  RiskProfileTestStart,
  useRiskProfileTest,
} from '@/features/risk-profile'

// 투자 스타일 테스트 (MVP-T01~T04). 화면을 떠나면 시도를 버린다
const NAV = [{ to: '/community', label: '커뮤니티' }]
const test = useRiskProfileTest()
const { step, startError, items, index, current, isLast, answers, isComplete } = test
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
    />
  </RiskProfileQuestionScreen>
</template>
