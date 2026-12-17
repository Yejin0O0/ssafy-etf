<script setup lang="ts">
import { computed, shallowRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ETF_LIST_DEFAULT_SORT,
  EtfList,
  EtfListSortPicker,
  EtfSearchStatus,
  etfListDefaultSort,
  formatDrop,
  parseDrop,
  parseEtfListSort,
  useEtfList,
  type EtfListSort,
  type SearchConditionKey,
  type SearchInterpretation,
} from '@/features/etf'
import { AiRecommendationCardSection, useAiRecommendationCard } from '@/features/recommendation'
import AppLayout from '@/shared/components/AppLayout.vue'
import { isBlankSearch } from '@/shared/format'
import {
  useCurrentHistoryEntryKey,
  useHistoryRestore,
  useHistoryRestoreReader,
} from '@/shared/composables/useHistoryRestore'

const route = useRoute()
const router = useRouter()

// 검색어가 있으면 일반 목록을 그 검색어로 좁힌다 (검색 중 목록, MVP-S02).
// 정규화해서 비는 검색어(공백뿐)는 서버도 검색어 없음으로 보므로 검색 중으로 보지 않는다 (MVP-S01 보충)
const q = computed(() => {
  const value = route.query.q
  return typeof value === 'string' && !isBlankSearch(value) ? value : undefined
})
const searching = computed(() => q.value !== undefined)
// 자연어 검색에서 칩 ✕로 뺀 조건. URL에 남아 뒤로가기·새로고침으로 복원된다 (MVP-L10)
const drop = computed(() => (searching.value ? parseDrop(route.query.drop) : []))

// 고른 정렬은 URL 쿼리로 유지해 상세에서 돌아와도 같다 (MVP-L08·S02, 화면 주소 /etfs?q=…&sort=…).
// 기본 정렬(검색 중이면 관련도순)이면 쿼리를 빼고, 정렬을 바꿀 때마다 기록을 쌓지 않도록 replace한다.
// 새 검색은 검색창이 정렬 쿼리를 빼서 관련도순으로 시작한다
const sort = computed<EtfListSort>({
  get: () => parseEtfListSort(route.query.sort, { searching: searching.value }),
  set: (next) => {
    const isDefault = next === etfListDefaultSort(searching.value)
    router.replace({ query: { ...route.query, sort: isDefault ? undefined : next } })
  },
})

// 검색 해제는 목록 갱신이라 기록을 하나 쌓는다. 관련도순이었다면 순자산총액순으로 돌아가고,
// 다른 정렬은 그대로 둔다 (MVP-S02). 순자산총액순은 기본 정렬이라 쿼리에서 뺀다
function clearSearch() {
  const kept =
    sort.value === 'relevance' || sort.value === ETF_LIST_DEFAULT_SORT ? undefined : sort.value
  router.push({ query: { ...route.query, q: undefined, drop: undefined, sort: kept } })
}

// 뒤로·앞으로가기면 불러온 목록을 그대로 쓰고, 그 밖에 들어오면 첫 페이지부터 다시 조회한다.
// 검색은 같은 화면에서 기록을 하나 쌓으므로, 목록이 기억하는 기록 식별자도 주소를 따라간다
const restore = useHistoryRestore()
const isRestoring = useHistoryRestoreReader()
const historyEntryKey = useCurrentHistoryEntryKey()

// 같은 검색어의 후속 요청(칩 ✕·정렬 변경)에 실을 이전 응답의 해석 키 (MVP-L10 보충: 좁히기와 정렬).
// 새 검색·검색 해제·'새로 보기'에는 보내지 않는다. 칩 ✕는 새 기록을 쌓지만 같은 검색어의 후속 요청이라 키를 이어 간다.
// 목록과 카드가 새 기록의 조회를 시작하기 전에 지워야 해서 sync로 둔다
const followUp = shallowRef<{ q: string; interpretation: SearchInterpretation } | null>(null)
let isDropping = false
watch(
  historyEntryKey,
  () => {
    if (!isDropping && !isRestoring()) followUp.value = null
  },
  { flush: 'sync' },
)
const followUpKey = () => {
  const current = followUp.value
  return current && current.q === q.value ? current.interpretation.interpretationKey : undefined
}

const list = useEtfList(sort, {
  restore,
  isRestoring,
  historyEntryKey,
  q,
  drop,
  interpretationKey: followUpKey,
})
watch(
  list.searchInterpretation,
  (interpretation) => {
    if (interpretation && q.value) followUp.value = { q: q.value, interpretation }
  },
  { immediate: true },
)

// AI 추천 카드는 추천 갱신에만 다시 조회한다. 정렬 변경으로는 바뀌지 않는다 (MVP-L06).
// 검색 중에는 검색어에 맞는 ETF 안에서 고르고, 검색 실행·해제 때 다시 조회한다 (MVP-S02)
const card = useAiRecommendationCard({
  restore,
  isRestoring,
  historyEntryKey,
  q,
  drop,
  interpretationKey: followUpKey,
})

/** 칩 ✕. 그 조건만 빼고 다시 검색한다. 검색처럼 기록을 쌓아 목록과 추천을 갱신한다 (MVP-L10) */
async function dropCondition(key: SearchConditionKey) {
  isDropping = true
  try {
    await router.push({ query: { ...route.query, drop: formatDrop([...drop.value, key]) } })
  } finally {
    isDropping = false
  }
}

/** 같은 검색어의 해석이 바뀌었다 (목록이나 카드가 409 ETF_SEARCH_INTERPRETATION_CHANGED) */
const interpretationChanged = computed(
  () => list.interpretationChanged.value || card.interpretationChanged.value,
)
// 해석이 바뀌어 첫 페이지를 받지 못한 동안에도 상단은 직전 해석(뜻으로 찾은 결과·칩)을 그대로 보여 준다
const shownInterpretation = computed(() => {
  if (list.searchInterpretation.value) return list.searchInterpretation.value
  const last = followUp.value
  if (!list.interpretationChanged.value || !last || last.q !== q.value) return null
  return last.interpretation
})

// '검색 결과가 바뀌었어요 · 새로 보기'. 키 없이 같은 검색어로 처음부터 다시 검색한다.
// 뺀 조건이 있으면 빼고 검색처럼 기록을 쌓고, 없으면 이 기록에서 목록과 추천을 다시 조회한다 (MVP-L10)
function reloadSearch() {
  followUp.value = null
  if (drop.value.length > 0) {
    router.push({ query: { ...route.query, drop: undefined } })
    return
  }
  reload()
}

// 새 종가 '새로 보기'는 목록과 추천을 함께 처음부터 다시 조회한다 (MVP-L01·L02·L06·L08 공통)
function reload() {
  list.reload()
  void card.refresh()
}
</script>

<template>
  <AppLayout tone="page">
    <h1 class="mb-4 text-24 font-black text-ink">ETF 목록</h1>
    <AiRecommendationCardSection
      :view="card.view.value"
      :is-pending="card.isPending.value"
      :is-error="card.isError.value"
      :result-path="card.resultPath.value"
      :q="q"
      @retry="card.interpretationChanged.value ? reloadSearch() : card.retry()"
    />
    <EtfSearchStatus
      v-if="q"
      :q="q"
      :total-count="list.totalCount.value"
      :interpretation="shownInterpretation"
      :dropped-count="drop.length"
      @clear="clearSearch"
      @drop="dropCondition"
    />
    <EtfListSortPicker v-model="sort" :searching="searching" />
    <EtfList
      :items="list.items.value"
      :base-date="list.baseDate.value"
      :sort="sort"
      :searching="searching"
      :is-pending="list.isPending.value"
      :is-error="list.isError.value"
      :has-next-page="list.hasNextPage.value"
      :is-fetching-next-page="list.isFetchingNextPage.value"
      :can-load-more="list.canLoadMore.value"
      :base-date-changed="list.baseDateChanged.value"
      :load-more-failed="list.loadMoreFailed.value"
      :interpretation-changed="interpretationChanged"
      @retry="list.retry()"
      @load-more="list.loadMore()"
      @retry-load-more="list.retryLoadMore()"
      @reload="reload()"
      @reload-search="reloadSearch()"
    />
  </AppLayout>
</template>
