<script lang="ts">
export type SearchSuggestion = {
  id: string
  name: string
  code: string
  /** 레버리지·인버스 배지 문구 */
  badge?: string
}
</script>

<script setup lang="ts">
import { computed, ref, useId, watch } from 'vue'

import BaseBadge from './BaseBadge.vue'

const MAX = 5

const props = withDefaults(
  defineProps<{
    /** 서버가 관련도순으로 준 후보. 앞에서 5개만 보여준다 */
    suggestions: SearchSuggestion[]
    placeholder?: string
    label?: string
    isLoading?: boolean
  }>(),
  { placeholder: 'ETF 이름이나 종목코드', label: 'ETF 검색', isLoading: false },
)

const emit = defineEmits<{
  /** 후보를 골랐을 때 (상세 화면으로 이동) */
  select: [item: SearchSuggestion]
  /** Enter·전체 보기 (검색 중 목록으로 이동). 빈 검색어('')면 검색을 풀고 전체 목록으로 돌아간다 */
  submit: [query: string]
}>()

const query = defineModel<string>({ required: true })
const id = useId()
const isOpen = ref(false)
const active = ref(-1)

const shown = computed(() => props.suggestions.slice(0, MAX))
const isExpanded = computed(() => isOpen.value && query.value.trim() !== '')

watch([query, () => props.suggestions], () => (active.value = -1))

function split(text: string) {
  const q = query.value.trim()
  const i = q ? text.toLowerCase().indexOf(q.toLowerCase()) : -1
  if (i < 0) return { before: text, hit: '', after: '' }
  return {
    before: text.slice(0, i),
    hit: text.slice(i, i + q.length),
    after: text.slice(i + q.length),
  }
}

function pick(item: SearchSuggestion) {
  isOpen.value = false
  emit('select', item)
}

function submit() {
  isOpen.value = false
  emit('submit', query.value.trim())
}

// v-model은 한글 조합이 끝나야 값을 바꾼다. 조합 중에도 후보가 따라오도록 input 이벤트로 직접 받는다.
function onInput(e: Event) {
  query.value = (e.target as HTMLInputElement).value
  isOpen.value = true
}

function onKeydown(e: KeyboardEvent) {
  // 조합을 끝내는 Enter·방향키는 IME가 쓴다 (keyCode 229는 isComposing이 없는 브라우저용)
  if (e.isComposing || e.keyCode === 229) return
  if (e.key === 'Escape') {
    isOpen.value = false
    return
  }
  if (e.key === 'Enter') {
    e.preventDefault()
    const item = shown.value[active.value]
    if (isExpanded.value && item) pick(item)
    else submit()
    return
  }
  if (e.key !== 'ArrowDown' && e.key !== 'ArrowUp') return
  e.preventDefault()
  isOpen.value = true
  const n = shown.value.length
  if (!n) return
  active.value = e.key === 'ArrowDown' ? (active.value + 1) % n : (active.value - 1 + n) % n
}
</script>

<template>
  <div class="relative w-full">
    <label
      class="flex h-12 items-center gap-2.5 rounded-xl border-2 border-line bg-surface px-4 transition duration-200 ease-soft focus-within:border-focus"
    >
      <svg aria-hidden="true" viewBox="0 0 20 20" class="size-5 flex-none text-ink-label">
        <circle cx="9" cy="9" r="6" fill="none" stroke="currentColor" stroke-width="1.8" />
        <path d="m13.5 13.5 4 4" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" />
      </svg>
      <input
        :value="query"
        type="search"
        role="combobox"
        autocomplete="off"
        :aria-label="label"
        :aria-expanded="isExpanded"
        :aria-controls="`${id}-list`"
        :aria-activedescendant="isExpanded && active >= 0 ? `${id}-opt-${active}` : undefined"
        :placeholder="placeholder"
        class="min-w-0 flex-1 bg-transparent text-16 font-semibold text-ink outline-none placeholder:font-medium placeholder:text-ink-faint [&::-webkit-search-cancel-button]:hidden"
        @focus="isOpen = true"
        @input="onInput"
        @blur="isOpen = false"
        @keydown="onKeydown"
      />
    </label>

    <div
      v-if="isExpanded"
      class="absolute inset-x-0 top-full z-20 mt-1.5 rounded-xl border border-line bg-surface p-1.5 shadow-pop"
    >
      <ul :id="`${id}-list`" role="listbox" :aria-label="`${label} 후보`">
        <li
          v-for="(item, i) in shown"
          :id="`${id}-opt-${i}`"
          :key="item.id"
          role="option"
          :aria-selected="i === active"
          :class="[
            'flex cursor-pointer items-center justify-between gap-3 rounded-md px-3 py-2.5 text-15 font-semibold text-ink',
            i === active ? 'bg-brand-soft' : 'hover:bg-page',
          ]"
          @mousedown.prevent="pick(item)"
          @mouseenter="active = i"
        >
          <span class="flex min-w-0 items-center gap-2">
            <span class="truncate"
              >{{ split(item.name).before
              }}<mark
                v-if="split(item.name).hit"
                class="bg-transparent font-extrabold text-brand"
                >{{ split(item.name).hit }}</mark
              >{{ split(item.name).after }}</span
            >
            <BaseBadge v-if="item.badge">{{ item.badge }}</BaseBadge>
          </span>
          <small class="flex-none font-mono text-13 text-ink-mute">{{ item.code }}</small>
        </li>
      </ul>
      <p v-if="!isLoading && shown.length === 0" class="px-3 py-2.5 text-14 text-ink-sub">
        일치하는 ETF가 없어요
      </p>
      <p v-if="isLoading" class="px-3 py-2.5 text-14 text-ink-mute">찾는 중…</p>
      <div class="mt-1 border-t border-line-soft pt-1">
        <button
          type="button"
          data-see-all
          class="w-full rounded-md px-3 py-2.5 text-left text-14 font-bold text-brand hover:bg-page"
          @mousedown.prevent
          @click="submit"
        >
          '{{ query.trim() }}' 검색 결과 전체 보기
        </button>
      </div>
    </div>
  </div>
</template>
