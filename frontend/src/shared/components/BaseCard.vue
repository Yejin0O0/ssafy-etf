<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    /** white: 정보 묶음, etf: ETF를 대표해서 보여주는 네이비 카드 */
    variant?: 'white' | 'etf'
    /** 눌러서 이동하는 카드면 true (hover 그림자) */
    isInteractive?: boolean
    as?: string
  }>(),
  { variant: 'white', isInteractive: false, as: 'div' },
)

const classes = computed(() => [
  'block rounded-2xl p-4 desktop:p-5',
  props.variant === 'etf'
    ? 'bg-linear-to-br from-card to-card-deep text-white shadow-hero'
    : 'bg-surface border border-line text-ink',
  props.isInteractive &&
    'transition duration-250 ease-soft hover:shadow-hover hover:-translate-y-0.5 focus-within:shadow-hover motion-reduce:hover:translate-y-0',
])
</script>

<template>
  <component :is="as" :class="classes"><slot /></component>
</template>
