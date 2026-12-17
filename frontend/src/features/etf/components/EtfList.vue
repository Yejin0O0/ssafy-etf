<script setup lang="ts">
import { useTemplateRef, watch } from 'vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseEmptyState from '@/shared/components/BaseEmptyState.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import { formatBaseDate } from '@/shared/format'

import { useListEndReached } from '../composables/useListEndReached'
import type { EtfListItem, EtfListSort } from '../types'
import EtfListRow from './EtfListRow.vue'

const props = defineProps<{
  items: EtfListItem[]
  baseDate: string | null
  isPending: boolean
  isError: boolean
  /** 받을 다음 페이지가 있다 (hasNext) */
  hasNextPage: boolean
  isFetchingNextPage: boolean
  /** 지금 다음 페이지를 불러와도 된다 */
  canLoadMore: boolean
  /** 다음 페이지를 받는 사이 새 종가가 공개됐다 (기준일 바뀜) */
  baseDateChanged: boolean
  /** 다음 페이지를 받지 못했다 */
  loadMoreFailed: boolean
  /** 같은 검색어의 후속 요청 사이 자연어 검색의 해석이 바뀌었다 (MVP-L10). 보이는 목록이 없어도 안내한다 */
  interpretationChanged?: boolean
  /** 거래대금순이면 행에 거래대금 열을 보여준다 (MVP-L01 보충) */
  sort?: EtfListSort
  /** 검색 중 목록이면 빈 목록을 결과 없음으로 안내한다 (MVP-S02) */
  searching?: boolean
}>()
const emit = defineEmits<{
  retry: []
  loadMore: []
  retryLoadMore: []
  reload: []
  reloadSearch: []
}>()

/** 목록 상단 출처. 같은 화면의 목록·검색 결과·AI 추천 카드에 한 번만 표시한다 (MVP-L01) */
const SOURCE = '출처: 한국거래소 통계정보, 제로인(ETFro)'

// 목록 끝 표지가 보이는 동안 불러올 수 있으면 다음 페이지를 부른다.
// 불러온 뒤에도 표지가 보이면(화면이 길면) 이어서 부른다 (MVP-L02)
const listEnd = useTemplateRef<HTMLElement>('listEnd')
const reached = useListEndReached(listEnd)
watch([reached, () => props.canLoadMore], ([isReached, canLoad]) => {
  if (isReached && canLoad) emit('loadMore')
})
</script>

<template>
  <div v-if="isPending" aria-busy="true" class="grid gap-3 py-4">
    <BaseSkeleton v-for="n in 5" :key="n" shape="text" :lines="2" />
  </div>
  <BaseErrorState v-else-if="isError && !interpretationChanged" @retry="$emit('retry')" />
  <template v-else-if="items.length === 0 && interpretationChanged" />
  <BaseEmptyState
    v-else-if="items.length === 0 && searching"
    title="검색 결과가 없어요"
    description="종목명이나 종목코드 6자리로 찾아보세요"
  />
  <BaseEmptyState
    v-else-if="items.length === 0"
    title="아직 보여줄 ETF가 없어요"
    description="종가가 공개되면 목록이 채워져요."
  />
  <section v-else aria-label="ETF 목록 영역">
    <p class="mb-2 flex flex-wrap items-center gap-x-3 text-13 text-ink-mute">
      <strong v-if="baseDate" class="font-semibold text-ink-label"
        >{{ formatBaseDate(baseDate, { style: 'short' }) }} 종가 기준</strong
      >
      <span>{{ SOURCE }}</span>
    </p>
    <ul aria-label="ETF 목록" class="rounded-xl border border-line bg-surface">
      <li v-for="etf in items" :key="etf.ticker" class="border-b border-line-soft last:border-b-0">
        <EtfListRow
          :etf="etf"
          :trade-value="sort === 'tradeValue,desc' ? etf.tradeValue : undefined"
        />
      </li>
    </ul>
    <div v-if="isFetchingNextPage" aria-busy="true" class="grid gap-3 py-4">
      <BaseSkeleton v-for="n in 2" :key="n" shape="text" :lines="2" />
    </div>
    <div
      v-if="loadMoreFailed"
      role="status"
      aria-label="더 불러오기 실패"
      class="mt-3 flex items-center justify-between gap-3 rounded-xl border border-caution-line bg-caution-soft px-4 py-3"
    >
      <span class="text-14 text-ink-body">목록을 더 불러오지 못했어요</span>
      <BaseButton variant="secondary" size="sm" @click="$emit('retryLoadMore')"
        >다시 시도</BaseButton
      >
    </div>
    <div
      v-if="baseDateChanged"
      role="status"
      aria-label="새 종가 안내"
      class="mt-3 flex items-center justify-between gap-3 rounded-xl border border-line bg-surface px-4 py-3"
    >
      <span class="text-14 font-semibold text-ink">새 종가가 나왔어요</span>
      <BaseButton variant="secondary" size="sm" @click="$emit('reload')">새로 보기</BaseButton>
    </div>
    <div v-if="hasNextPage" ref="listEnd" aria-hidden="true" class="h-px" />
  </section>
  <div
    v-if="interpretationChanged && !isPending"
    role="status"
    aria-label="검색 결과 바뀜 안내"
    class="mt-3 flex items-center justify-between gap-3 rounded-xl border border-line bg-surface px-4 py-3"
  >
    <span class="text-14 font-semibold text-ink">검색 결과가 바뀌었어요</span>
    <BaseButton variant="secondary" size="sm" @click="$emit('reloadSearch')">새로 보기</BaseButton>
  </div>
</template>
