<script setup lang="ts">
import BaseEmptyState from '@/shared/components/BaseEmptyState.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import { formatBaseDate } from '@/shared/format'

import type { EtfListResponse, EtfListSort } from '../types'
import EtfListRow from './EtfListRow.vue'

defineProps<{
  data: EtfListResponse | undefined
  isPending: boolean
  isError: boolean
  /** 거래대금순이면 행에 거래대금 열을 보여준다 (MVP-L01 보충) */
  sort?: EtfListSort
}>()
defineEmits<{ retry: [] }>()

/** 목록 상단 출처. 같은 화면의 목록·검색 결과·AI 추천 카드에 한 번만 표시한다 (MVP-L01) */
const SOURCE = '출처: 한국거래소 통계정보, 제로인(ETFro)'
</script>

<template>
  <div v-if="isPending" aria-busy="true" class="grid gap-3 py-4">
    <BaseSkeleton v-for="n in 5" :key="n" shape="text" :lines="2" />
  </div>
  <BaseErrorState v-else-if="isError" @retry="$emit('retry')" />
  <BaseEmptyState
    v-else-if="!data || data.items.length === 0"
    title="아직 보여줄 ETF가 없어요"
    description="종가가 공개되면 목록이 채워져요."
  />
  <section v-else aria-label="ETF 목록 영역">
    <p class="mb-2 flex flex-wrap items-center gap-x-3 text-13 text-ink-mute">
      <strong v-if="data.baseDate" class="font-semibold text-ink-label"
        >{{ formatBaseDate(data.baseDate, { style: 'short' }) }} 종가 기준</strong
      >
      <span>{{ SOURCE }}</span>
    </p>
    <ul aria-label="ETF 목록" class="rounded-xl border border-line bg-surface">
      <li
        v-for="etf in data.items"
        :key="etf.ticker"
        class="border-b border-line-soft last:border-b-0"
      >
        <EtfListRow
          :etf="etf"
          :trade-value="sort === 'tradeValue,desc' ? etf.tradeValue : undefined"
        />
      </li>
    </ul>
  </section>
</template>
