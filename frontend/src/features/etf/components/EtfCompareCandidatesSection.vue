<script setup lang="ts">
import { computed } from 'vue'

import BaseButton from '@/shared/components/BaseButton.vue'

import {
  compareCandidatePath,
  holdingOverlapReason,
  sameIndexReason,
} from '../compareCandidateReasons'
import type { EtfCompareCandidates } from '../types'

/**
 * 상세 화면의 비교 후보 ETF 영역 (CMP-03). 같은 지수 ETF와 주요 종목 겹침 ETF를 이유 문구와 함께 각 최대 3행으로 보여 준다.
 * 행 이름은 그 ETF 상세로, [비교하기]는 같은 탭에서 기준 ETF를 첫 번째 열로 둔 비교 화면으로 간다(push라 뒤로가기로 돌아온다).
 * 후보가 없는 목록은 소제목째 숨기고, 둘 다 비면 아무것도 그리지 않는다. '비교에 담기' 버튼은 두지 않는다.
 */
const props = defineProps<{ baseTicker: string; candidates: EtfCompareCandidates }>()

/** 목록마다 보이는 행 수 (CMP-03) */
const MAX_ROWS = 3

type CandidateRow = { ticker: string; name: string; reason: string }
type CandidateList = { key: 'same-index' | 'holding-overlap'; title: string; rows: CandidateRow[] }

const lists = computed<CandidateList[]>(() =>
  [
    {
      key: 'same-index' as const,
      title: '같은 지수 ETF',
      rows: props.candidates.sameIndex.slice(0, MAX_ROWS).map((c) => ({
        ticker: c.ticker,
        name: c.name,
        reason: sameIndexReason(c),
      })),
    },
    {
      key: 'holding-overlap' as const,
      title: '주요 종목 겹침 ETF',
      rows: props.candidates.holdingOverlap.slice(0, MAX_ROWS).map((c) => ({
        ticker: c.ticker,
        name: c.name,
        reason: holdingOverlapReason(c),
      })),
    },
  ].filter((list) => list.rows.length > 0),
)
</script>

<template>
  <section
    v-if="lists.length > 0"
    data-area="compare-candidates"
    aria-labelledby="ds-compare-candidates"
    class="grid gap-3"
  >
    <h2 id="ds-compare-candidates" class="text-18 font-extrabold text-ink">
      이 ETF와 비교해 볼 만한 ETF
    </h2>
    <div class="grid gap-5 rounded-xl bg-surface px-5 py-4">
      <div v-for="list in lists" :key="list.key" :data-list="list.key" class="grid gap-1">
        <h3 class="text-14 font-bold text-ink">{{ list.title }}</h3>
        <ul class="divide-y divide-line">
          <li
            v-for="row in list.rows"
            :key="row.ticker"
            :data-candidate="row.ticker"
            class="flex items-center gap-3 py-3"
          >
            <div class="grid min-w-0 flex-1 gap-0.5">
              <p class="flex min-w-0 items-baseline gap-1.5">
                <RouterLink
                  :to="`/etf/${row.ticker}`"
                  data-testid="candidate-name"
                  class="line-clamp-2 text-14 font-semibold text-ink hover:text-brand focus-visible:outline-2 focus-visible:outline-focus"
                  >{{ row.name }}</RouterLink
                >
                <span class="shrink-0 text-12 text-ink-mute tabular-nums">{{ row.ticker }}</span>
              </p>
              <p class="text-13 text-ink-mute">{{ row.reason }}</p>
            </div>
            <BaseButton
              variant="secondary"
              size="sm"
              class="shrink-0"
              :to="compareCandidatePath(baseTicker, row.ticker)"
              :aria-label="`${row.name} 비교하기`"
              >비교하기</BaseButton
            >
          </li>
        </ul>
      </div>
    </div>
  </section>
</template>
