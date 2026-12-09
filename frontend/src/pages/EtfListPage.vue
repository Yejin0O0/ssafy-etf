<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ETF_LIST_DEFAULT_SORT,
  EtfList,
  EtfListSortPicker,
  parseEtfListSort,
  useEtfList,
  type EtfListSort,
} from '@/features/etf'
import AppLayout from '@/shared/components/AppLayout.vue'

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
const list = useEtfList(sort)
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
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
      @retry="list.retry()"
      @load-more="list.loadMore()"
      @reload="list.reload()"
    />
  </AppLayout>
</template>
