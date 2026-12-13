<script lang="ts">
/** 글에 붙인 ETF 태그. 화면에 이름을 보여주려고 종목명을 함께 둔다. 서버에는 종목코드만 보낸다 */
/**
 * 고른 ETF 태그. 수정 화면의 기존 태그는 상세 응답에 이름이 없어 name이 null이고,
 * 상장폐지됐으면 isDelisted로 배지를 붙인다 (MVP-C04)
 */
export type PostEtfTag = { ticker: string; name: string | null; isDelisted?: boolean }
</script>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { etfLeverageBadge, useEtfSearchSuggestions } from '@/features/etf'
import BaseSearchInput, { type SearchSuggestion } from '@/shared/components/BaseSearchInput.vue'
import BaseBadge from '@/shared/components/BaseBadge.vue'

/**
 * 글 작성·수정 화면의 ETF 태그 고르기 (MVP-C03·C04 공통: ETF 태그 선택).
 * 검색은 ETF 검색 드롭다운(MVP-S01)과 같은 목록 API를 관련도순 5개로 쓴다. 상장폐지 ETF는 후보에 나오지 않는다.
 * 고르면 태그를 바꾸고 검색칸을 비운다. 검색을 취소하거나 결과가 없으면 태그를 건드리지 않는다.
 */
defineProps<{
  /** 서버가 이 태그를 거절했을 때 보여줄 안내 */
  error?: string
}>()

const tag = defineModel<PostEtfTag | null>({ required: true })

const query = ref('')
const term = ref('')
const suggestions = useEtfSearchSuggestions(term)
const isStale = computed(() => query.value.trim() !== term.value.trim())
const items = computed<SearchSuggestion[]>(() =>
  (isStale.value ? [] : (suggestions.data.value?.items ?? [])).map((etf) => ({
    id: etf.ticker,
    name: etf.name,
    code: etf.ticker,
    badge: etfLeverageBadge(etf.yieldMultiple) ?? undefined,
  })),
)

function select(item: SearchSuggestion) {
  tag.value = { ticker: item.code, name: item.name }
  query.value = ''
  term.value = ''
}
</script>

<template>
  <div class="grid gap-2">
    <span class="text-13 font-bold text-ink-label">ETF 태그 (선택)</span>
    <p
      v-if="tag"
      data-etf-tag
      class="inline-flex w-fit items-center gap-2 rounded-full bg-brand-soft py-1 pr-1.5 pl-3 text-14 font-bold text-brand"
    >
      <BaseBadge v-if="tag.isDelisted" tone="caution">상장폐지</BaseBadge>
      <span v-if="tag.name">{{ tag.name }}</span>
      <small class="font-mono text-12 text-ink-mute">{{ tag.ticker }}</small>
      <button
        type="button"
        :aria-label="`${tag.name ?? tag.ticker} 태그 빼기`"
        class="grid size-6 place-items-center rounded-full hover:bg-surface"
        @click="tag = null"
      >
        <span aria-hidden="true">✕</span>
      </button>
    </p>
    <BaseSearchInput
      v-model="query"
      :suggestions="items"
      label="태그할 ETF 검색"
      :is-loading="suggestions.isPending.value || isStale"
      :is-error="suggestions.isError.value"
      @term="term = $event"
      @select="select"
    />
    <p v-if="error" data-error role="alert" class="text-13 font-semibold text-caution">
      {{ error }}
    </p>
  </div>
</template>
