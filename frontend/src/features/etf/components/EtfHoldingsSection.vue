<script setup lang="ts">
import { computed, ref } from 'vue'

import BaseBadge from '@/shared/components/BaseBadge.vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseTooltip from '@/shared/components/BaseTooltip.vue'
import {
  MISSING,
  MISSING_HINT,
  formatBaseDate,
  formatPercent,
  missingReasonText,
} from '@/shared/format'

import type { EtfDetailHoldings } from '../types'

/**
 * 상세 구성종목 영역 (MVP-D03·D07). ETFro가 공개한 구성종목을 상위 10개부터 보이고 [전체 보기]로 펼친다.
 * 현금·설정현금액·선물 행은 빼지 않고 순위대로 세며 종목 행과 다르게 보인다. 공개된 목록을 전체 종목이라고 부르지 않는다.
 * 행은 눌러도 동작이 없다. 구성종목을 받지 못했으면(빈 목록) 영역 전체가 미확인이다.
 * 운용사가 일부만 공개했으면(BE 판정) 라벨 옆에 '운용사가 일부만 공개했어요'를 붙인다.
 */
const props = defineProps<{ holdings: EtfDetailHoldings }>()

/** 처음 보이는 행 수 (MVP-D03) */
const PREVIEW_COUNT = 10

const isExpanded = ref(false)
const items = computed(() => props.holdings.items)
const visible = computed(() =>
  isExpanded.value ? items.value : items.value.slice(0, PREVIEW_COUNT),
)
const canExpand = computed(() => !isExpanded.value && items.value.length > PREVIEW_COUNT)
const baseDateText = computed(() =>
  props.holdings.baseDate ? `${formatBaseDate(props.holdings.baseDate)} 기준` : null,
)
</script>

<template>
  <section data-area="holdings" aria-labelledby="ds-holdings" class="grid gap-3">
    <div class="flex flex-wrap items-center gap-1.5">
      <h2 id="ds-holdings" class="text-18 font-extrabold text-ink">구성종목</h2>
      <span v-if="baseDateText" data-testid="holdings-base-date" class="text-12 text-ink-mute">{{
        baseDateText
      }}</span>
      <BaseBadge v-if="holdings.delayed" data-testid="holdings-delayed">지연</BaseBadge>
    </div>

    <div class="grid gap-3 rounded-xl bg-surface px-5 py-4">
      <p v-if="items.length === 0" data-testid="holdings-missing" class="text-14 text-ink">
        <BaseTooltip :text="MISSING_HINT">{{ MISSING }}</BaseTooltip>
      </p>

      <template v-else>
        <p class="flex flex-wrap items-center gap-1.5 text-13 text-ink-mute">
          <span>공개된 구성종목 {{ items.length }}개</span>
          <BaseBadge
            v-if="holdings.partiallyDisclosed"
            tone="neutral"
            data-testid="holdings-partial"
            >운용사가 일부만 공개했어요</BaseBadge
          >
        </p>
        <table class="w-full text-14">
          <thead class="text-12 text-ink-mute">
            <tr>
              <th scope="col" class="w-12 py-1 text-left font-normal">순위</th>
              <th scope="col" class="py-1 text-left font-normal">종목</th>
              <th scope="col" class="w-24 py-1 text-right font-normal">비중</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="item in visible"
              :key="item.rank"
              data-holding
              :data-kind="item.cashOrDerivative ? 'cash' : 'stock'"
              :class="item.cashOrDerivative ? 'bg-sunken text-ink-label' : 'text-ink'"
            >
              <td class="py-2 pl-2 tabular-nums text-ink-mute">{{ item.rank }}</td>
              <td class="py-2">
                <BaseTooltip v-if="item.name === null" :text="MISSING_HINT">{{
                  MISSING
                }}</BaseTooltip>
                <template v-else>{{ item.name }}</template>
                <BaseBadge v-if="item.cashOrDerivative" tone="neutral" class="ml-1.5"
                  >현금·파생</BaseBadge
                >
              </td>
              <td class="py-2 pr-2 text-right tabular-nums">
                {{ formatPercent(item.weight, { missing: missingReasonText('UNDISCLOSED') }) }}
              </td>
            </tr>
          </tbody>
        </table>
        <BaseButton
          v-if="canExpand"
          variant="secondary"
          size="sm"
          data-testid="holdings-expand"
          @click="isExpanded = true"
        >
          전체 보기
        </BaseButton>
      </template>
    </div>
  </section>
</template>
