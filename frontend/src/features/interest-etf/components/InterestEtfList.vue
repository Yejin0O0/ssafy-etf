<script setup lang="ts">
import { EtfListRow } from '@/features/etf'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseHeartButton from '@/shared/components/BaseHeartButton.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import { formatBaseDate } from '@/shared/format'

import type { InterestEtfItem } from '../types'

/**
 * 관심 ETF 목록 (MVP-W03). 행은 일반 목록 행을 쓰고 오른쪽에 채워진 하트를 둔다. 하트를 누르면 해제한다(MVP-W02).
 * 정렬 선택·무한 스크롤 없이 서버가 준 순서(최근 찜한 순, 상장폐지는 뒤)로 한 번에 그린다.
 * 종가 기준일이 오래되어도 경고하지 않는다(종가 스냅샷).
 */
defineProps<{
  items: InterestEtfItem[]
  /** 화면에 있는 동안 로그인이 지워졌으면 로그인 안내를 보여준다 */
  loginPath?: string
  baseDate: string | null
  isPending: boolean
  isError: boolean
}>()

defineEmits<{ retry: []; remove: [ticker: string] }>()

/** 목록 상단 출처. 이 화면에 한 번만 표시한다 (MVP-W03) */
const SOURCE = '출처: 한국거래소 통계정보, 제로인(ETFro)'
</script>

<template>
  <section v-if="loginPath" class="rounded-2xl border border-line bg-surface p-8">
    <h2 class="text-20 font-extrabold text-ink">로그인이 필요해요.</h2>
    <p class="mt-3 text-15 text-ink-body">관심 ETF를 보려면 먼저 로그인해 주세요.</p>
    <RouterLink :to="loginPath" class="mt-6 inline-block text-15 font-bold text-brand"
      >로그인하기 →</RouterLink
    >
  </section>
  <div v-else-if="isPending" aria-busy="true" class="grid gap-3">
    <BaseSkeleton v-for="n in 5" :key="n" shape="text" :lines="2" />
  </div>
  <BaseErrorState v-else-if="isError" @retry="$emit('retry')" />
  <p v-else-if="items.length === 0" class="py-10 text-center text-15 text-ink-sub">
    아직 관심 ETF가 없어요
  </p>
  <section v-else aria-label="관심 ETF 목록 영역">
    <p class="mb-2 flex flex-wrap items-center gap-x-3 text-13 text-ink-mute">
      <strong v-if="baseDate" class="font-semibold text-ink-label"
        >{{ formatBaseDate(baseDate, { style: 'short' }) }} 종가 기준</strong
      >
      <span>{{ SOURCE }}</span>
    </p>
    <ul aria-label="관심 ETF 목록" class="rounded-xl border border-line bg-surface">
      <li
        v-for="etf in items"
        :key="etf.ticker"
        class="flex items-center border-b border-line-soft pr-4 last:border-b-0"
      >
        <EtfListRow :etf="etf" :delisted="etf.delisted" class="min-w-0 flex-1" />
        <BaseHeartButton
          :is-pressed="true"
          :label="`${etf.name} 관심 ETF 찜`"
          @toggle="$emit('remove', etf.ticker)"
        />
      </li>
    </ul>
  </section>
</template>
