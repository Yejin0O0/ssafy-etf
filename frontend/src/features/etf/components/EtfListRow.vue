<script setup lang="ts">
import { computed } from 'vue'

import BaseBadge from '@/shared/components/BaseBadge.vue'
import BaseChangeRate from '@/shared/components/BaseChangeRate.vue'
import BaseRiskGauge from '@/shared/components/BaseRiskGauge.vue'
import BaseTooltip from '@/shared/components/BaseTooltip.vue'
import { MISSING_HINT, formatLargeWon, formatPercent, formatWon } from '@/shared/format'

import { etfClassTag, etfLeverageBadge } from '../etfRowLabels'
import type { EtfRowValues } from '../types'

/**
 * ETF 목록 한 행 (MVP-L01 보충: 행 구성). 일반 목록·검색 중 목록·관심 ETF 목록이 같은 행을 쓴다.
 * 찜 버튼과 찜 표시는 두지 않는다. 행 전체가 상세로 가는 링크다.
 * 거래대금은 거래대금순으로 정렬했을 때만 열로 보여주므로, 넘겼을 때만 칸을 만든다(null은 결측 `-`).
 * 관심 ETF 목록의 상장폐지 행(delisted)은 '상장폐지' 배지만 붙이고, 지난 값을 지금 값처럼 보이지 않게
 * 위험 수준과 숫자 칸을 모두 숨긴다(MVP-W03, 상세의 상장폐지 표시 MVP-D01과 같은 기준).
 */
const props = defineProps<{ etf: EtfRowValues; tradeValue?: number | null; delisted?: boolean }>()

const classTag = computed(() => etfClassTag(props.etf.assetClass, props.etf.region))
const leverageBadge = computed(() => etfLeverageBadge(props.etf.yieldMultiple))
// 종가 미갱신이면 등락률은 비운다(MVP-L01). 서버도 비워 보내지만 행에서 한 번 더 지킨다
const changeRate = computed(() => (props.etf.stale ? null : props.etf.changeRate))
// 종가 미갱신이면 거래대금도 비운다(MVP-L01)
const tradeValue = computed(() =>
  props.tradeValue === undefined ? undefined : props.etf.stale ? null : props.tradeValue,
)
const amounts = computed(() => [
  {
    key: 'totalFee',
    label: '총보수',
    value: props.etf.totalFee,
    text: formatPercent(props.etf.totalFee),
  },
  {
    key: 'netAssets',
    label: '순자산총액',
    value: props.etf.netAssets,
    text: formatLargeWon(props.etf.netAssets),
  },
  {
    key: 'closePrice',
    label: '현재가',
    value: props.etf.closePrice,
    text: formatWon(props.etf.closePrice),
  },
  ...(tradeValue.value === undefined
    ? []
    : [
        {
          key: 'tradeValue',
          label: '거래대금',
          value: tradeValue.value,
          text: formatLargeWon(tradeValue.value),
        },
      ]),
])
</script>

<template>
  <!-- 이름 링크를 행 전체로 넓힌다. 위험 수준 ⓘ 버튼이 링크 안에 들어가지 않게 하려는 것이다 -->
  <div class="relative flex flex-wrap items-center gap-x-6 gap-y-2 px-5 py-4 hover:bg-page">
    <div class="min-w-0 flex-1 basis-56">
      <div class="flex flex-wrap items-center gap-1.5">
        <RouterLink
          :to="`/etf/${encodeURIComponent(etf.ticker)}`"
          class="text-15 font-bold text-ink after:absolute after:inset-0 focus-visible:outline-2 focus-visible:outline-focus"
          >{{ etf.name }}</RouterLink
        >
        <BaseBadge v-if="leverageBadge">{{ leverageBadge }}</BaseBadge>
        <BaseBadge v-if="delisted" tone="neutral">상장폐지</BaseBadge>
        <BaseBadge v-else-if="etf.stale" tone="neutral">종가 미갱신</BaseBadge>
      </div>
      <p class="mt-0.5 flex items-center gap-2 text-13 text-ink-mute">
        <span class="tabular-nums">{{ etf.ticker }}</span>
        <span aria-hidden="true">·</span>
        <BaseTooltip v-if="classTag.missing" class="relative z-10" :text="MISSING_HINT">{{
          classTag.text
        }}</BaseTooltip>
        <span v-else>{{ classTag.text }}</span>
      </p>
    </div>

    <!-- 게이지 글자를 눌러도 상세로 가고, ⓘ·툴팁만 링크 위에서 받는다 -->
    <div
      v-if="!delisted"
      class="pointer-events-none relative z-10 [&_[tabindex]]:pointer-events-auto [&_button]:pointer-events-auto"
    >
      <BaseRiskGauge
        :risk-level="etf.riskLevel"
        :missing-reason="etf.missingReasons.riskLevel"
        tip-align="end"
      />
    </div>

    <dl v-if="!delisted" class="flex flex-wrap items-center gap-x-6 gap-y-1 text-right">
      <div v-for="amount in amounts" :key="amount.key" :data-cell="amount.key" class="w-24">
        <dt class="text-12 text-ink-mute">{{ amount.label }}</dt>
        <dd class="text-14 font-semibold text-ink tabular-nums">
          <BaseTooltip v-if="amount.value === null" class="relative z-10" :text="MISSING_HINT">{{
            amount.text
          }}</BaseTooltip>
          <template v-else>{{ amount.text }}</template>
        </dd>
      </div>
      <div data-cell="changeRate" class="w-24">
        <dt class="text-12 text-ink-mute">등락률</dt>
        <dd class="pointer-events-none relative z-10 text-14 [&_[tabindex]]:pointer-events-auto">
          <BaseChangeRate :rate="changeRate" />
        </dd>
      </div>
    </dl>
  </div>
</template>
