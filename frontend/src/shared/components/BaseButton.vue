<script setup lang="ts">
import { computed } from 'vue'
import type { RouteLocationRaw } from 'vue-router'

type Variant = 'primary' | 'secondary' | 'text' | 'danger'
type Size = 'lg' | 'md' | 'sm'

const props = withDefaults(
  defineProps<{
    /** primary는 화면당 하나. 버튼 바탕에 brand(블루)는 쓰지 않는다. */
    variant?: Variant
    size?: Size
    type?: 'button' | 'submit' | 'reset'
    disabled?: boolean
    /** 있으면 같은 모양의 내부 이동 링크(RouterLink)로 그린다. type·disabled는 쓰지 않는다 */
    to?: RouteLocationRaw
  }>(),
  { variant: 'primary', size: 'md', type: 'button', disabled: false },
)

const VARIANT: Record<Variant, string[]> = {
  primary: ['bg-ink', 'text-white', 'hover:opacity-90'],
  secondary: ['bg-surface', 'border', 'border-line', 'text-ink', 'hover:border-brand-line'],
  text: ['text-ink-label', 'hover:text-brand'],
  danger: ['bg-caution', 'text-white', 'hover:opacity-90'],
}

const SIZE: Record<Size, string[]> = {
  lg: ['h-12', 'px-6', 'text-16', 'rounded-lg'],
  md: ['h-11', 'px-5', 'text-15', 'rounded-lg'],
  sm: ['h-9', 'px-4', 'text-14', 'rounded-md'],
}

const classes = computed(() => [
  'inline-flex items-center justify-center gap-1.5 font-bold transition duration-200 ease-soft',
  'focus-visible:outline-2 focus-visible:outline-offset-3 focus-visible:outline-focus',
  'disabled:cursor-not-allowed disabled:opacity-35',
  ...VARIANT[props.variant],
  ...SIZE[props.size],
])
</script>

<template>
  <RouterLink v-if="to !== undefined" :to="to" :class="classes">
    <slot />
  </RouterLink>
  <button v-else :type="type" :disabled="disabled" :class="classes">
    <slot />
  </button>
</template>
