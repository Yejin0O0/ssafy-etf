<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ETF_LIST_DEFAULT_SORT,
  EtfList,
  EtfListSortPicker,
  EtfSearchBox,
  EtfSearchStatus,
  etfListDefaultSort,
  parseEtfListSort,
  useEtfList,
  type EtfListSort,
} from '@/features/etf'
import { AiRecommendationCardSection, useAiRecommendationCard } from '@/features/recommendation'
import AppLayout from '@/shared/components/AppLayout.vue'
import { isBlankSearch } from '@/shared/format'
import {
  useCurrentHistoryEntryKey,
  useHistoryRestore,
  useHistoryRestoreReader,
} from '@/shared/composables/useHistoryRestore'

const NAV = [{ to: '/community', label: '커뮤니티' }]
const route = useRoute()
const router = useRouter()

// 검색어가 있으면 일반 목록을 그 검색어로 좁힌다 (검색 중 목록, MVP-S02).
// 정규화해서 비는 검색어(공백뿐)는 서버도 검색어 없음으로 보므로 검색 중으로 보지 않는다 (MVP-S01 보충)
const q = computed(() => {
  const value = route.query.q
  return typeof value === 'string' && !isBlankSearch(value) ? value : undefined
})
const searching = computed(() => q.value !== undefined)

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
  router.push({ query: { ...route.query, q: undefined, sort: kept } })
}

// 뒤로·앞으로가기면 불러온 목록을 그대로 쓰고, 그 밖에 들어오면 첫 페이지부터 다시 조회한다.
// 검색은 같은 화면에서 기록을 하나 쌓으므로, 목록이 기억하는 기록 식별자도 주소를 따라간다
const restore = useHistoryRestore()
const isRestoring = useHistoryRestoreReader()
const historyEntryKey = useCurrentHistoryEntryKey()
const list = useEtfList(sort, { restore, isRestoring, historyEntryKey, q })

// AI 추천 카드는 추천 갱신에만 다시 조회한다. 정렬 변경으로는 바뀌지 않는다 (MVP-L06).
// 검색 중 카드(검색어로 후보를 좁히기)는 아직 없어 검색 중에는 숨기고, 검색을 풀면 다시 조회한다
const card = useAiRecommendationCard({
  restore,
  isRestoring,
  historyEntryKey,
  q,
})

// 새 종가 '새로 보기'는 목록과 추천을 함께 처음부터 다시 조회한다 (MVP-L01·L02·L06·L08 공통)
function reload() {
  list.reload()
  if (!searching.value) void card.refresh()
}
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <template #search><EtfSearchBox /></template>
    <h1 class="mb-4 text-24 font-black text-ink">ETF 목록</h1>
    <AiRecommendationCardSection
      v-if="!searching"
      :view="card.view.value"
      :is-pending="card.isPending.value"
      :is-error="card.isError.value"
      :result-path="card.resultPath.value"
      @retry="card.retry()"
    />
    <EtfSearchStatus v-if="q" :q="q" :total-count="list.totalCount.value" @clear="clearSearch" />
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
      @retry="list.retry()"
      @load-more="list.loadMore()"
      @retry-load-more="list.retryLoadMore()"
      @reload="reload()"
    />
  </AppLayout>
</template>
