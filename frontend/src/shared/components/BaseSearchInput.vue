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
import { computed, onBeforeUnmount, onMounted, ref, useId, watch } from 'vue'

import { findSearchMatch, isBlankSearch } from '@/shared/format'

import BaseBadge from './BaseBadge.vue'

const MAX = 5
/** 서버 검색어 한도와 같다 (MVP-S01 보충: 검색어 길이와 정규화) */
const MAX_LENGTH = 50
/** 검색창 예시를 바꾸는 간격 (MVP-L10 보충: 검색창 예시) */
const EXAMPLE_INTERVAL_MS = 4000

const props = withDefaults(
  defineProps<{
    /** 서버가 관련도순으로 준 후보. 앞에서 5개만 보여준다 */
    suggestions: SearchSuggestion[]
    placeholder?: string
    label?: string
    isLoading?: boolean
    /** 조회에 실패했다. 드롭다운을 보여주지 않는다 (MVP-S01 보충) */
    isError?: boolean
    /** 후보가 5개를 넘는다. 이때만 '검색 결과 전체 보기'를 둔다 */
    hasMore?: boolean
    /** 검색창 예시. placeholder로 돌려 보여 주고, 빈 입력 드롭다운에 누를 수 있는 목록으로 보여 준다 (MVP-L10) */
    examples?: readonly string[]
    /** 빈 입력 드롭다운의 예시 목록 제목 */
    examplesTitle?: string
    /** 후보가 없을 때의 안내 제목과 설명. 설명이 비면 제목만 보여 준다 */
    emptyTitle?: string
    emptyHint?: string
    /** 막는다. 입력·드롭다운을 쓸 수 없다 (CMP-01: 비교할 ETF가 2개 찼을 때) */
    disabled?: boolean
  }>(),
  {
    placeholder: 'ETF 이름이나 종목코드',
    label: 'ETF 검색',
    isLoading: false,
    isError: false,
    hasMore: false,
    examples: () => [],
    examplesTitle: '이렇게도 찾을 수 있어요',
    emptyTitle: '검색 결과가 없어요',
    emptyHint: '종목명이나 종목코드 6자리로 찾아보세요',
    disabled: false,
  },
)

const emit = defineEmits<{
  /** 후보를 골랐을 때 (상세 화면으로 이동) */
  select: [item: SearchSuggestion]
  /** Enter·전체 보기 (검색 중 목록으로 이동). 빈칸이면 보내지 않는다. 검색 해제는 ✕로만 한다 (MVP-S02) */
  submit: [query: string]
  /** 드롭다운을 조회할 검색어. 한글 조합 중에는 보내지 않고 조합이 끝나면 보낸다 */
  term: [query: string]
}>()

const query = defineModel<string>({ required: true })
const id = useId()
const isOpen = ref(false)
const active = ref(-1)
const composing = ref(false)

const shown = computed(() => props.suggestions.slice(0, MAX))
/** 빈 입력이면 조회 없이 예시 목록을 보여 준다. MVP-S01의 '빈 입력이면 드롭다운을 보여 주지 않는다'의 예외다 (MVP-L10) */
const isShowingExamples = computed(() => isBlankSearch(query.value) && props.examples.length > 0)
const isExpanded = computed(
  () =>
    !props.disabled &&
    isOpen.value &&
    (isShowingExamples.value || (!isBlankSearch(query.value) && !props.isError)),
)
/** 방향키로 고를 수 있는 항목 수 */
const optionCount = computed(() =>
  isShowingExamples.value ? props.examples.length : shown.value.length,
)

// 포커스가 없고 칸이 비어 있을 때만 예시를 돌린다. 움직임 줄이기 설정이면 첫 예시로 고정한다
const isFocused = ref(false)
const reducedMotion = ref(true)
const exampleIndex = ref(0)
const shownPlaceholder = computed(() => {
  const example = props.examples[exampleIndex.value % Math.max(props.examples.length, 1)]
  return example ? `예: ${example}` : props.placeholder
})
const isRotating = computed(
  () =>
    !reducedMotion.value &&
    props.examples.length > 1 &&
    !isFocused.value &&
    isBlankSearch(query.value),
)
let timer: ReturnType<typeof setInterval> | undefined
function stopRotating() {
  clearInterval(timer)
  timer = undefined
}
watch(isRotating, (on) => {
  stopRotating()
  if (on)
    timer = setInterval(
      () => (exampleIndex.value = (exampleIndex.value + 1) % props.examples.length),
      EXAMPLE_INTERVAL_MS,
    )
})
// 화면이 떠 있는 동안 설정을 바꿔도 따른다
let motionQuery: MediaQueryList | undefined
// 켜지면 첫 예시로 고정한다 (MVP-L10 보충: 검색창 예시)
function onMotionChange(e: { matches: boolean }) {
  reducedMotion.value = e.matches
  if (e.matches) exampleIndex.value = 0
}
onMounted(() => {
  if (typeof matchMedia !== 'function') {
    reducedMotion.value = false
    return
  }
  motionQuery = matchMedia('(prefers-reduced-motion: reduce)')
  reducedMotion.value = motionQuery.matches
  motionQuery.addEventListener?.('change', onMotionChange)
})
onBeforeUnmount(() => {
  stopRotating()
  motionQuery?.removeEventListener?.('change', onMotionChange)
})

watch([query, () => props.suggestions], () => (active.value = -1))

// 서버와 같은 정규화로 비교해 공백·대소문자·전각이 달라도 강조한다
function split(text: string) {
  const match = findSearchMatch(text, query.value)
  if (!match) return { before: text, hit: '', after: '' }
  return {
    before: text.slice(0, match.start),
    hit: text.slice(match.start, match.end),
    after: text.slice(match.end),
  }
}

function pick(item: SearchSuggestion) {
  isOpen.value = false
  emit('select', item)
}

/** 예시를 고르면 그 문장으로 검색한다 */
function pickExample(example: string) {
  isOpen.value = false
  query.value = example
  // 같은 검색어로 이미 검색 중이면 주소가 바뀌지 않으므로, 조회할 검색어도 칸의 글자와 맞춘다
  emit('term', example)
  emit('submit', example)
}

function submit() {
  if (isBlankSearch(query.value)) return
  isOpen.value = false
  emit('submit', query.value.trim())
}

// v-model은 한글 조합이 끝나야 값을 바꾼다. 칸의 글자가 조합 중에도 지워지지 않도록 input 이벤트로 직접 받고,
// 조회할 검색어(term)는 조합이 끝났을 때만 보낸다 (MVP-S01)
// query.value는 부모가 v-model 값을 바꿔야 새 값이 되므로, 이벤트의 값을 그대로 보낸다
function onInput(e: Event) {
  const value = (e.target as HTMLInputElement).value
  query.value = value
  isOpen.value = true
  if (!composing.value && !(e as InputEvent).isComposing) emit('term', value)
}

function onCompositionEnd(e: CompositionEvent) {
  composing.value = false
  const value = (e.target as HTMLInputElement).value
  query.value = value
  emit('term', value)
}

function onFocus() {
  isFocused.value = true
  isOpen.value = true
}

function onBlur() {
  isFocused.value = false
  isOpen.value = false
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
    const example = isShowingExamples.value ? props.examples[active.value] : undefined
    const item = isShowingExamples.value ? undefined : shown.value[active.value]
    if (isExpanded.value && example) pickExample(example)
    else if (isExpanded.value && item) pick(item)
    else submit()
    return
  }
  if (e.key !== 'ArrowDown' && e.key !== 'ArrowUp') return
  e.preventDefault()
  isOpen.value = true
  const n = optionCount.value
  if (!n) return
  active.value = e.key === 'ArrowDown' ? (active.value + 1) % n : (active.value - 1 + n) % n
}
</script>

<template>
  <div class="relative w-full">
    <label
      :class="[
        'flex h-12 items-center gap-2.5 rounded-xl border-2 border-line px-4 transition duration-200 ease-soft focus-within:border-focus',
        disabled ? 'bg-sunken' : 'bg-surface',
      ]"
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
        :maxlength="MAX_LENGTH"
        :disabled="disabled"
        :aria-label="label"
        :aria-expanded="isExpanded"
        :aria-controls="`${id}-list`"
        :aria-activedescendant="isExpanded && active >= 0 ? `${id}-opt-${active}` : undefined"
        :placeholder="shownPlaceholder"
        class="min-w-0 flex-1 bg-transparent text-16 font-semibold text-ink outline-none placeholder:font-medium placeholder:text-ink-faint [&::-webkit-search-cancel-button]:hidden"
        @focus="onFocus"
        @click="isOpen = true"
        @input="onInput"
        @compositionstart="composing = true"
        @compositionend="onCompositionEnd"
        @blur="onBlur"
        @keydown="onKeydown"
      />
    </label>

    <div
      v-if="isExpanded"
      class="absolute inset-x-0 top-full z-20 mt-1.5 rounded-xl desktop:min-w-72 border border-line bg-surface p-1.5 shadow-pop"
    >
      <template v-if="isShowingExamples">
        <p class="px-3 pt-2 pb-1 text-13 font-semibold text-ink-mute">{{ examplesTitle }}</p>
        <ul :id="`${id}-list`" role="listbox" :aria-label="examplesTitle">
          <li
            v-for="(example, i) in examples"
            :id="`${id}-opt-${i}`"
            :key="example"
            role="option"
            :aria-selected="i === active"
            :class="[
              'cursor-pointer rounded-md px-3 py-2.5 text-15 font-semibold text-ink',
              i === active ? 'bg-brand-soft' : 'hover:bg-page',
            ]"
            @mousedown.prevent="pickExample(example)"
            @mouseenter="active = i"
          >
            {{ example }}
          </li>
        </ul>
      </template>
      <template v-else>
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
        <div v-if="!isLoading && shown.length === 0" class="px-3 py-2.5">
          <p class="text-14 font-semibold text-ink-sub">{{ emptyTitle }}</p>
          <p v-if="emptyHint" class="mt-0.5 text-13 text-ink-mute">{{ emptyHint }}</p>
        </div>
        <p v-if="isLoading" class="px-3 py-2.5 text-14 text-ink-mute">찾는 중…</p>
        <div v-if="hasMore && !isLoading" class="mt-1 border-t border-line-soft pt-1">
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
      </template>
    </div>
  </div>
</template>
