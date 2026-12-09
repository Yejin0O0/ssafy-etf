<script setup lang="ts">
import { computed } from 'vue'

import BaseChip from '@/shared/components/BaseChip.vue'

import { HOME_INDEX_LABEL, NO_REPRESENTATIVE, homeIndexClassTag } from '../homeIndex'
import type { HomeEtfIndexItem } from '../types'

// 홈 히어로의 "지금 보는 카드" 요약: ETF 이름·분류·종목코드 (MVP-H01·H02)
const props = defineProps<{ item: HomeEtfIndexItem | undefined }>()

const label = computed(() => (props.item ? HOME_INDEX_LABEL[props.item.homeIndex] : undefined))
const classTag = computed(() => (props.item ? homeIndexClassTag(props.item) : undefined))
</script>

<template>
  <div class="grid min-h-24 content-start gap-3">
    <template v-if="item && label">
      <p class="text-13 font-bold text-ink-label">지금 보는 ETF · {{ label.name }}</p>
      <template v-if="item.ticker !== null">
        <p class="text-24 font-extrabold tracking-tight text-ink">{{ item.name }}</p>
        <div class="flex flex-wrap gap-2">
          <BaseChip>{{ classTag?.text }}</BaseChip>
          <BaseChip class="font-mono">{{ item.ticker }}</BaseChip>
        </div>
      </template>
      <p v-else class="text-18 font-bold text-ink-sub">{{ NO_REPRESENTATIVE }}</p>
    </template>
  </div>
</template>
