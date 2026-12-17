<script setup lang="ts">
import { computed } from 'vue'

import {
  MISSING,
  MISSING_HINT,
  type MissingReasonCode,
  RISK_LEVEL_LABELS,
  missingReasonText,
} from '@/shared/format'

import BaseBadge from './BaseBadge.vue'
import BaseInfoTip from './BaseInfoTip.vue'
import BaseTooltip from './BaseTooltip.vue'

type RiskLevel = 1 | 2 | 3 | 4 | 5 | 6

const props = withDefaults(
  defineProps<{
    /** 위험 수준. 1단계가 가장 위험하다(용어집). 없으면 null */
    riskLevel: RiskLevel | number | null
    /** short: 카드용 '변동 ■■■□□□ 보통' + ⓘ, full: 상세용 '가격 변동 보통 · 서비스 산출 기준' + 설명 (MVP-D05) */
    variant?: 'short' | 'full'
    /** 시세 이력이 156주보다 짧아 대체 기준으로 계산했을 때 (전체 형에서만 표시) */
    isFallback?: boolean
    /** 전체 형의 설명 한 줄(산출 방식별 문장). 없으면 기본 설명 (짧은 형 ⓘ 툴팁은 바꾸지 않는다) */
    description?: string
    /** 위험 수준이 없을 때의 결측 사유(응답 missingReasons.riskLevel). 없으면 미확인 */
    missingReason?: MissingReasonCode
    /** 짧은 형 ⓘ 설명 위치. 게이지가 행 오른쪽 끝에 놓이면 end (BaseInfoTip align) */
    tipAlign?: 'center' | 'end'
  }>(),
  { variant: 'short', isFallback: false, tipAlign: 'center' },
)

const EXPLAIN =
  '최근 3년 동안 가격이 오르내린 폭이에요. 클수록 짧은 기간에 많이 오르거나 내릴 수 있어요.'
const LABEL = RISK_LEVEL_LABELS
// Tailwind가 클래스를 찾을 수 있게 이름을 그대로 적는다
const FILL = ['bg-risk-1', 'bg-risk-2', 'bg-risk-3', 'bg-risk-4', 'bg-risk-5', 'bg-risk-6'] as const

const level = computed(() =>
  props.riskLevel !== null &&
  Number.isInteger(props.riskLevel) &&
  props.riskLevel >= 1 &&
  props.riskLevel <= 6
    ? props.riskLevel
    : null,
)
// 사유가 있으면 '변동 확인 중'처럼 사유 문구를, 없으면 '-'와 '데이터 미확인' 툴팁을 쓴다
const missingText = computed(() =>
  props.missingReason
    ? missingReasonText(props.missingReason, {
        subject: props.variant === 'full' ? '가격 변동 정보' : '변동',
      })
    : null,
)
const filled = computed(() => (level.value ? 7 - level.value : 0))
const label = computed(() => (level.value ? LABEL[level.value - 1] : ''))
</script>

<template>
  <span v-if="level === null && missingText" class="text-13 font-medium text-ink-mute">{{
    missingText
  }}</span>
  <BaseTooltip v-else-if="level === null" :text="MISSING_HINT">{{ MISSING }}</BaseTooltip>

  <!-- 좁은 칸(비교 화면 모바일 열)에서는 줄을 바꿔 칸 밖으로 넘치지 않는다 -->
  <span v-else-if="variant === 'short'" class="inline-flex flex-wrap items-center gap-x-2 gap-y-1">
    <!-- 칸은 그림일 뿐이고, 읽는 내용은 화면 글자 '변동 보통'이 맡는다 (MVP-D05: 단계 숫자를 보여주지 않는다) -->
    <span class="inline-flex flex-wrap items-center gap-x-2 gap-y-1">
      <span class="text-13 text-ink-mute">변동</span>
      <span class="inline-flex gap-1" aria-hidden="true">
        <i
          v-for="n in 6"
          :key="n"
          :data-cell="n <= filled ? 'on' : 'off'"
          :class="['h-2.5 w-5 rounded-sm', n <= filled ? FILL[level - 1] : 'bg-risk-empty']"
        />
      </span>
      <span data-label class="text-14 font-bold text-ink">{{ label }}</span>
    </span>
    <BaseInfoTip label="위험 수준" :text="EXPLAIN" :align="tipAlign" />
  </span>

  <div v-else class="grid gap-2">
    <span class="inline-flex gap-1.5" aria-hidden="true">
      <i
        v-for="n in 6"
        :key="n"
        :data-cell="n <= filled ? 'on' : 'off'"
        :class="['h-3.5 w-8 rounded-sm', n <= filled ? FILL[level - 1] : 'bg-risk-empty']"
      />
    </span>
    <p class="flex flex-wrap items-center gap-2 text-16 font-extrabold text-ink">
      가격 변동 {{ label }}
      <span class="text-13 font-medium text-ink-mute">· 서비스 산출 기준</span>
      <BaseBadge v-if="isFallback" tone="neutral">대체 기준</BaseBadge>
    </p>
    <p class="text-14 text-ink-sub">{{ description ?? EXPLAIN }}</p>
  </div>
</template>
