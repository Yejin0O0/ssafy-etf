<script setup lang="ts">
import { computed } from 'vue'

import { etfClassTag } from '@/features/etf'
import BaseCard from '@/shared/components/BaseCard.vue'
import BaseRiskGauge from '@/shared/components/BaseRiskGauge.vue'
import BaseTooltip from '@/shared/components/BaseTooltip.vue'
import { MISSING, MISSING_HINT, formatBaseDate, formatPercent } from '@/shared/format'

import type { AiRecommendationCardItem } from '../types'

/**
 * AI 추천 카드의 ETF 하나 (MVP-L06). 종목명·종목코드·총보수·위험 수준·분류 태그·상위 구성종목 3개·데이터 기준일을 보여 준다.
 * 위험 수준은 상세와 같은 공용 게이지의 짧은 형이다(MVP-D05). 찜 버튼·찜 표시·레버리지 배지·선정 이유는 두지 않는다.
 * 카드 전체가 상세로 가는 링크다.
 */
const props = defineProps<{ etf: AiRecommendationCardItem }>()
/** 상세로 가는 링크를 눌렀을 때만 알린다. 툴팁·ⓘ를 누른 것은 카드 선택이 아니다 */
defineEmits<{ select: [ticker: string] }>()

const classTag = computed(() => etfClassTag(props.etf.assetClass, props.etf.region))
const holdings = computed(() => props.etf.topHoldings.join(' · '))
</script>

<template>
  <BaseCard as="li" is-interactive class="relative grid content-start gap-3">
    <div class="min-w-0">
      <RouterLink
        :to="`/etf/${encodeURIComponent(etf.ticker)}`"
        @click="$emit('select', etf.ticker)"
        class="text-16 font-extrabold text-ink after:absolute after:inset-0 after:rounded-2xl focus-visible:outline-2 focus-visible:outline-focus"
        >{{ etf.name }}</RouterLink
      >
      <p class="mt-0.5 flex items-center gap-2 text-13 text-ink-mute">
        <span class="tabular-nums">{{ etf.ticker }}</span>
        <span aria-hidden="true">·</span>
        <BaseTooltip
          v-if="classTag.missing"
          data-class-tag
          class="relative z-10"
          :text="MISSING_HINT"
          >{{ classTag.text }}</BaseTooltip
        >
        <span v-else data-class-tag>{{ classTag.text }}</span>
      </p>
    </div>

    <!-- ⓘ·툴팁만 링크 위에서 받는다 -->
    <div
      class="pointer-events-none relative z-10 [&_[tabindex]]:pointer-events-auto [&_button]:pointer-events-auto"
    >
      <BaseRiskGauge :risk-level="etf.riskLevel" :missing-reason="etf.missingReasons.riskLevel" />
    </div>

    <dl class="grid grid-cols-[auto_1fr] gap-x-3 gap-y-1 text-13">
      <dt class="text-ink-mute">총보수</dt>
      <dd data-total-fee class="font-bold text-ink tabular-nums">
        {{ formatPercent(etf.totalFee) }}
      </dd>
      <dt class="text-ink-mute">구성종목</dt>
      <dd data-holdings class="min-w-0 break-words text-ink-body">
        <BaseTooltip v-if="!holdings" class="relative z-10" :text="MISSING_HINT">{{
          MISSING
        }}</BaseTooltip>
        <template v-else>{{ holdings }}</template>
      </dd>
    </dl>

    <p data-base-date class="text-12 text-ink-mute">
      데이터 기준일 {{ formatBaseDate(etf.dataBaseDate) }}
    </p>
  </BaseCard>
</template>
