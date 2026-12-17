<script setup lang="ts">
import { computed, ref } from 'vue'

import BaseSearchInput, { type SearchSuggestion } from '@/shared/components/BaseSearchInput.vue'
import { etfLeverageBadge, useEtfSearchSuggestions } from '@/features/etf'

/**
 * 비교 화면 상단의 담기 검색 바 (CMP-01 보충: 담기와 빼기).
 * 헤더 검색창(MVP-S01)과 같은 드롭다운 검색을 쓰지만, 항목을 고르면 상세 화면으로 가지 않고 비교에 담는다.
 * 상장폐지 ETF는 검색 대상이 아니라 새로 담을 수 없다. 이미 담긴 ETF는 후보에서 뺀다.
 */
const props = defineProps<{
  /** 지금 담긴 ETF 종목코드 */
  codes: readonly string[]
  /** 2개가 찼다 */
  disabled: boolean
}>()

const emit = defineEmits<{ add: [code: string] }>()

const query = ref('')
/** 드롭다운을 조회할 검색어. 한글 조합이 끝난 입력만 들어온다 */
const term = ref('')
const suggestions = useEtfSearchSuggestions(term)
const isStale = computed(() => query.value.trim() !== term.value.trim())
const items = computed<SearchSuggestion[]>(() =>
  (isStale.value ? [] : (suggestions.data.value?.items ?? []))
    .filter((etf) => !props.codes.includes(etf.ticker))
    .map((etf) => ({
      id: etf.ticker,
      name: etf.name,
      code: etf.ticker,
      badge: etfLeverageBadge(etf.yieldMultiple) ?? undefined,
    })),
)

function add(item: SearchSuggestion) {
  emit('add', item.code)
  query.value = ''
  term.value = ''
}
</script>

<template>
  <BaseSearchInput
    v-model="query"
    label="비교할 ETF 검색"
    :placeholder="disabled ? '하나를 빼면 다시 담을 수 있어요' : '비교할 ETF 이름이나 종목코드'"
    :suggestions="items"
    :is-loading="suggestions.isPending.value || isStale"
    :is-error="suggestions.isError.value"
    :disabled="disabled"
    @term="term = $event"
    @select="add"
  />
</template>
