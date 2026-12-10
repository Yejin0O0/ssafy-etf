<script setup lang="ts">
import { computed } from 'vue'

/**
 * 검색 중 목록 상단 줄 (MVP-S02): "'OO' 검색 결과 N개 · ✕ 검색 해제".
 * 개수는 조회가 끝나야 알 수 있어 그 전에는 검색어와 해제만 보여준다
 */
const props = defineProps<{ q: string; totalCount: number | null }>()
defineEmits<{ clear: [] }>()

const summary = computed(() => {
  const count = props.totalCount === null ? '' : ` ${props.totalCount.toLocaleString('ko-KR')}개`
  return `'${props.q}' 검색 결과${count}`
})
</script>

<template>
  <div class="mb-3 flex flex-wrap items-center gap-x-2 gap-y-1">
    <p role="status" aria-label="검색 결과 개수" class="text-15 font-semibold text-ink">
      {{ summary }}
    </p>
    <span aria-hidden="true" class="text-ink-mute">·</span>
    <button
      type="button"
      aria-label="검색 해제"
      class="rounded-md text-14 font-semibold text-ink-label hover:text-brand focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
      @click="$emit('clear')"
    >
      <span aria-hidden="true">✕</span> 검색 해제
    </button>
  </div>
</template>
