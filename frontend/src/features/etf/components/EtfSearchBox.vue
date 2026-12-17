<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import BaseSearchInput, { type SearchSuggestion } from '@/shared/components/BaseSearchInput.vue'
import { ETF_SEARCH_SUGGESTION_SIZE, useEtfSearchSuggestions } from '../api/useEtfSearchSuggestions'
import { etfLeverageBadge } from '../etfRowLabels'
import { NATURAL_LANGUAGE_SEARCH_EXAMPLES } from '../naturalLanguageSearchExamples'

/**
 * 모든 화면의 전역 헤더에 있는 ETF 검색창 (MVP-S01, MVP-H03).
 * 입력은 드롭다운만 조회하고 일반 목록·AI 추천 카드는 바꾸지 않는다.
 * 검색 실행은 ETF 목록 화면 주소(`/etfs?q=…`)만 바꾼다. 목록을 좁히는 처리는 검색 중 목록(MVP-S02)이 한다.
 * 자연어로도 찾을 수 있다는 것을 알리도록 placeholder와 빈 입력 드롭다운에 자연어 예시를 보여 준다 (MVP-L10 보충: 검색창 예시).
 * 드롭다운은 종목 검색만 조회하고 자연어 검색을 하지 않으므로, 종목 결과가 없으면 Enter로 뜻으로 찾아보라고 안내한다.
 */
const route = useRoute()
const router = useRouter()

const searched = computed(() => (typeof route.query.q === 'string' ? route.query.q : ''))
/** 칸에 보이는 글자. 검색 중이면 실행된 검색어로 채운다 */
const query = ref(searched.value)
/** 드롭다운을 조회할 검색어. 한글 조합이 끝난 입력만 들어온다. 검색 중이면 그 검색어의 후보를 미리 둔다 */
const term = ref(searched.value)
// 다른 곳에서 검색이 바뀌면(뒤로가기, 검색 해제) 칸도 따라간다
watch(searched, (next) => {
  query.value = next
  term.value = next
})

// 현재 검색어의 응답이 아직 없으면(조회 중, 한글 첫 글자 조합 중) 결과 없음 대신 찾는 중으로 본다
const suggestions = useEtfSearchSuggestions(term)
/** 칸의 글자와 조회한 검색어가 다르다(한글 조합 중). 이전 검색어의 후보는 보이지 않는다 */
const isStale = computed(() => query.value.trim() !== term.value.trim())
const items = computed<SearchSuggestion[]>(() =>
  (isStale.value ? [] : (suggestions.data.value?.items ?? [])).map((etf) => ({
    id: etf.ticker,
    name: etf.name,
    code: etf.ticker,
    badge: etfLeverageBadge(etf.yieldMultiple) ?? undefined,
  })),
)
const hasMore = computed(
  () =>
    !isStale.value && (suggestions.data.value?.page.totalCount ?? 0) > ETF_SEARCH_SUGGESTION_SIZE,
)

function openDetail(item: SearchSuggestion) {
  router.push(`/etf/${item.code}`)
}

// 새 검색은 관련도순으로 시작하므로 정렬 쿼리는 뺀다 (MVP-S02). 자연어 검색에서 뺀 조건도 뺀다 (MVP-L10).
// 메인에서는 ETF 목록 화면으로 간다
function search(q: string) {
  const query =
    route.path === '/etfs' ? { ...route.query, sort: undefined, drop: undefined, q } : { q }
  router.push({ path: '/etfs', query })
}
</script>

<template>
  <BaseSearchInput
    v-model="query"
    label="ETF 이름이나 원하는 조건으로 검색"
    :examples="NATURAL_LANGUAGE_SEARCH_EXAMPLES"
    empty-title="Enter를 누르면 뜻으로 찾아봐요"
    empty-hint=""
    :suggestions="items"
    :has-more="hasMore"
    :is-loading="suggestions.isPending.value || isStale"
    :is-error="suggestions.isError.value"
    @term="term = $event"
    @select="openDetail"
    @submit="search"
  />
</template>
