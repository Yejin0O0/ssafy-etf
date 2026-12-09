<script setup lang="ts">
import { computed } from 'vue'
import BaseChip from '@/shared/components/BaseChip.vue'

import { ETF_LIST_SORTS } from '../etfListSorts'
import type { EtfListSort } from '../types'

/** 일반 목록 정렬 선택 (MVP-L08). 하나만 고르는 칩이고, 고른 정렬의 한 줄 설명을 아래에 둔다 */
const props = defineProps<{ modelValue: EtfListSort }>()
defineEmits<{ 'update:modelValue': [value: EtfListSort] }>()

const selected = computed(() => ETF_LIST_SORTS.find((sort) => sort.value === props.modelValue))
</script>

<template>
  <div class="mb-3">
    <div role="group" aria-label="정렬" class="flex flex-wrap gap-2">
      <BaseChip
        v-for="sort in ETF_LIST_SORTS"
        :key="sort.value"
        mode="single"
        :is-selected="sort.value === modelValue"
        @toggle="$emit('update:modelValue', sort.value)"
        >{{ sort.label }}</BaseChip
      >
    </div>
    <p v-if="selected" class="mt-2 text-13 text-ink-mute">{{ selected.description }}</p>
  </div>
</template>
