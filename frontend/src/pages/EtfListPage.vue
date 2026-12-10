<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ETF_LIST_DEFAULT_SORT,
  EtfList,
  EtfListSortPicker,
  EtfSearchBox,
  parseEtfListSort,
  useEtfList,
  type EtfListSort,
} from '@/features/etf'
import AppLayout from '@/shared/components/AppLayout.vue'
import {
  useCurrentHistoryEntryKey,
  useHistoryRestore,
  useHistoryRestoreReader,
} from '@/shared/composables/useHistoryRestore'

const NAV = [{ to: '/community', label: '커뮤니티' }]
const route = useRoute()
const router = useRouter()

// 고른 정렬은 URL 쿼리로 유지해 상세에서 돌아와도 같다 (MVP-L08, 화면 주소 /etfs?sort=…).
// 기본 정렬이면 쿼리를 빼고, 정렬을 바꿀 때마다 기록을 쌓지 않도록 replace한다
const sort = computed<EtfListSort>({
  get: () => parseEtfListSort(route.query.sort),
  set: (next) => {
    const query = { ...route.query, sort: next === ETF_LIST_DEFAULT_SORT ? undefined : next }
    router.replace({ query })
  },
})
// 뒤로·앞으로가기면 불러온 목록을 그대로 쓰고, 그 밖에 들어오면 첫 페이지부터 다시 조회한다
// 검색어가 있으면 일반 목록을 그 검색어로 좁힌다 (MVP-S02). 결과 개수·✕ 해제·관련도순 정렬은 검색 03에서 붙인다
const q = computed(() => (typeof route.query.q === 'string' ? route.query.q : undefined))
// 검색은 같은 화면에서 기록을 하나 쌓으므로, 목록이 기억하는 기록 식별자도 주소를 따라간다
const list = useEtfList(sort, {
  restore: useHistoryRestore(),
  isRestoring: useHistoryRestoreReader(),
  historyEntryKey: useCurrentHistoryEntryKey(),
  q,
})
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <template #search><EtfSearchBox /></template>
    <h1 class="mb-4 text-24 font-black text-ink">ETF 목록</h1>
    <EtfListSortPicker v-model="sort" />
    <EtfList
      :items="list.items.value"
      :base-date="list.baseDate.value"
      :sort="sort"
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
      @reload="list.reload()"
    />
  </AppLayout>
</template>
