<script setup lang="ts">
import { computed } from 'vue'

import { MISSING, MISSING_HINT, formatBaseDate, formatSignedPercent } from '@/shared/format'

import BaseTooltip from './BaseTooltip.vue'

const props = defineProps<{
  /** 등락률. 소수 비율(0.0123 = 1.23%), 없으면 null */
  rate: number | null
  /** YYYY-MM-DD. 넘기면 옆에 "기준"으로 표시한다 */
  baseDate?: string | null
}>()

const text = computed(() => formatSignedPercent(props.rate))
const direction = computed(() => {
  if (props.rate === null || !/[+−]/.test(text.value)) return 'flat'
  return props.rate > 0 ? 'up' : 'down'
})
const COLOR = { up: 'text-up', down: 'text-down', flat: 'text-ink' } as const
const TONE = computed(() =>
  props.rate === null ? 'font-medium text-ink-mute' : ['font-bold', COLOR[direction.value]],
)
</script>

<template>
  <span :class="['inline-flex items-baseline gap-1 tabular-nums', TONE]">
    <BaseTooltip v-if="rate === null" :text="MISSING_HINT">{{ MISSING }}</BaseTooltip>
    <template v-else>
      <span v-if="direction !== 'flat'" aria-hidden="true" class="text-12">{{
        direction === 'up' ? '▲' : '▼'
      }}</span>
      <span v-if="direction !== 'flat'" class="sr-only">{{
        direction === 'up' ? '상승' : '하락'
      }}</span>
      <span>{{ text }}</span>
    </template>
    <small v-if="baseDate" class="ml-1 text-12 font-normal text-ink-mute"
      >{{ formatBaseDate(baseDate) }} 기준</small
    >
  </span>
</template>
