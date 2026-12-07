<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    /** 넘기면 누를 수 있는 선택 칩, 안 넘기면 정보 태그 */
    isSelected?: boolean
    /** single: 하나만 고르기(정렬), multi: 여러 개 켜기(필터) */
    mode?: 'single' | 'multi'
  }>(),
  { isSelected: undefined, mode: 'single' },
)

defineEmits<{ toggle: [] }>()

const isSelectable = computed(() => props.isSelected !== undefined)
const classes = computed(() => [
  'inline-flex h-8 items-center gap-1.5 rounded-full border px-3 text-13 font-bold whitespace-nowrap',
  props.isSelected
    ? props.mode === 'multi'
      ? 'bg-brand-soft border-brand-line text-brand'
      : 'bg-ink border-ink text-white'
    : 'bg-surface border-line text-ink',
  isSelectable.value &&
    'cursor-pointer transition duration-200 ease-soft focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus',
  isSelectable.value && !props.isSelected && 'hover:border-brand-line',
])
</script>

<template>
  <button
    v-if="isSelectable"
    type="button"
    :aria-pressed="isSelected"
    :class="classes"
    @click="$emit('toggle')"
  >
    <slot />
  </button>
  <span v-else :class="classes"><slot /></span>
</template>
