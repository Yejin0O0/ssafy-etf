<script setup lang="ts">
import { computed } from 'vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseChip from '@/shared/components/BaseChip.vue'

import { NATURAL_LANGUAGE_SEARCH_EXAMPLES } from '../naturalLanguageSearchExamples'
import { searchConditionLabel } from '../searchConditions'
import type { SearchConditionKey, SearchInterpretation } from '../types'

/**
 * 검색 중 목록 상단 줄 (MVP-S02): "'OO' 검색 결과 N개 · ✕ 검색 해제".
 * 자연어 검색이면 "'OO' 뜻으로 찾은 결과 N개"와 해석 조건 칩을 보여주고, 칩 ✕로 조건을 하나씩 뺀다 (MVP-L10).
 * ETF를 찾는 검색이 아니면(searchIntent OTHER) 안내와 검색창 예시를 보여준다.
 * 개수는 조회가 끝나야 알 수 있어 그 전에는 검색어와 해제만 보여준다
 */
const props = withDefaults(
  defineProps<{
    q: string
    totalCount: number | null
    /** 자연어 검색의 해석. 종목 검색이면 null */
    interpretation?: SearchInterpretation | null
    /** 뺀 조건 수(URL `drop`) */
    droppedCount?: number
  }>(),
  { interpretation: null, droppedCount: 0 },
)
defineEmits<{ clear: []; drop: [key: SearchConditionKey] }>()

const isOther = computed(() => props.interpretation?.searchIntent === 'OTHER')
/**
 * "조건을 모두 뺐어요" (MVP-L10 보충: 검색 중 목록 표시). 요구사항 문장 순서대로
 * 칩을 모두 뺐고(남은 칩이 없고, 뺀 조건이 있다) `hasRemainingMeaning`이 거짓이다. 이때 서버는 목록을 좁히지 않는다.
 * 처음부터 칩이 없던 해석(뺀 조건 없음)은 여기에 들지 않는다
 */
const isAllDropped = computed(
  () =>
    !!props.interpretation &&
    props.interpretation.conditions.length === 0 &&
    props.droppedCount > 0 &&
    !props.interpretation.hasRemainingMeaning,
)
const chips = computed(() =>
  (props.interpretation?.conditions ?? []).map((condition) => ({
    key: condition.key,
    id: `${condition.key}:${condition.value ?? ''}`,
    label: searchConditionLabel(condition),
  })),
)
const summary = computed(() => {
  if (isAllDropped.value) return '조건을 모두 뺐어요'
  const count = props.totalCount === null ? '' : ` ${props.totalCount.toLocaleString('ko-KR')}개`
  const kind = props.interpretation ? '뜻으로 찾은 결과' : '검색 결과'
  return `'${props.q}' ${kind}${count}`
})
</script>

<template>
  <section
    v-if="isOther"
    aria-label="검색 안내"
    class="mb-3 grid gap-2 rounded-xl border border-line bg-surface px-4 py-3"
  >
    <div class="flex flex-wrap items-center gap-x-2 gap-y-1">
      <p class="text-15 font-semibold text-ink">ETF를 찾는 검색만 할 수 있어요</p>
      <span aria-hidden="true" class="text-ink-mute">·</span>
      <BaseButton variant="text" size="sm" aria-label="검색 해제" @click="$emit('clear')">
        <span aria-hidden="true">✕</span> 검색 해제
      </BaseButton>
    </div>
    <p class="text-13 text-ink-mute">이렇게 찾아보세요</p>
    <ul aria-label="검색 예시" class="flex flex-wrap gap-2">
      <li v-for="example in NATURAL_LANGUAGE_SEARCH_EXAMPLES" :key="example">
        <RouterLink :to="{ path: '/etfs', query: { q: example } }">
          <BaseChip>{{ example }}</BaseChip>
        </RouterLink>
      </li>
    </ul>
  </section>
  <div v-else class="mb-3 grid gap-2">
    <div class="flex flex-wrap items-center gap-x-2 gap-y-1">
      <p role="status" aria-label="검색 결과 개수" class="text-15 font-semibold text-ink">
        {{ summary }}
      </p>
      <span aria-hidden="true" class="text-ink-mute">·</span>
      <BaseButton variant="text" size="sm" aria-label="검색 해제" @click="$emit('clear')">
        <span aria-hidden="true">✕</span> 검색 해제
      </BaseButton>
    </div>
    <ul v-if="chips.length > 0" aria-label="해석 조건" class="flex flex-wrap gap-2">
      <li v-for="chip in chips" :key="chip.id">
        <BaseChip>
          {{ chip.label }}
          <button
            type="button"
            :aria-label="`${chip.label} 조건 빼기`"
            class="cursor-pointer text-ink-mute hover:text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
            @click="$emit('drop', chip.key)"
          >
            ✕
          </button>
        </BaseChip>
      </li>
    </ul>
  </div>
</template>
