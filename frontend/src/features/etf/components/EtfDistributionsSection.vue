<script setup lang="ts">
import { computed } from 'vue'

import BaseBadge from '@/shared/components/BaseBadge.vue'
import BaseTooltip from '@/shared/components/BaseTooltip.vue'
import { MISSING, MISSING_HINT, formatBaseDate, formatPercent } from '@/shared/format'

import { distributionFrequencyLabel, formatDistributionAmount } from '../distributionLabels'
import type { EtfDetailDistributions } from '../types'

/**
 * ETF 상세 분배금 영역 (MVP-D06·D07). 지급 주기, 최근 12개월 분배율, 지급 내역 표를 보여준다.
 * 분배율이 없으면(null, 이전 API 응답이라 필드가 없을 때 포함) 사유를 모르는 미확인이라 '-'와 데이터 미확인 툴팁이다.
 * 지급 내역은 BE가 지급기준일 최신순으로 보내므로 받은 순서대로 그린다. 상장폐지 ETF는 부모가 이 영역을 그리지 않는다.
 */
const props = defineProps<{ distributions: EtfDetailDistributions }>()

const frequencyText = computed(() => distributionFrequencyLabel(props.distributions.frequency))
const hasPayments = computed(() => props.distributions.payments.length > 0)
const isNone = computed(() => props.distributions.frequency === 'NONE')
</script>

<template>
  <section data-area="distributions" aria-labelledby="ds-distributions" class="grid gap-3">
    <div class="flex flex-wrap items-center gap-1.5">
      <h2 id="ds-distributions" class="text-18 font-extrabold text-ink">분배금</h2>
      <span
        v-if="distributions.baseDate"
        data-testid="distributions-date"
        class="text-12 text-ink-mute"
        >· {{ formatBaseDate(distributions.baseDate) }} 기준</span
      >
      <BaseBadge v-if="distributions.delayed" data-testid="distributions-delayed">지연</BaseBadge>
    </div>

    <div class="grid gap-3 rounded-xl bg-surface px-5 py-4">
      <dl class="grid grid-cols-2 gap-3">
        <div v-if="frequencyText !== null" data-cell="frequency">
          <dt class="text-12 text-ink-mute">지급 주기</dt>
          <dd class="text-14 font-semibold text-ink">{{ frequencyText }}</dd>
        </div>
        <div data-cell="yield">
          <dt class="text-12 text-ink-mute">최근 12개월 분배율</dt>
          <dd class="text-14 font-semibold text-ink tabular-nums">
            <BaseTooltip v-if="distributions.rate == null" :text="MISSING_HINT">{{
              MISSING
            }}</BaseTooltip>
            <template v-else>{{ formatPercent(distributions.rate) }}</template>
          </dd>
        </div>
      </dl>

      <table v-if="hasPayments" class="w-full text-14 tabular-nums">
        <caption class="sr-only">
          최근 분배금 지급 내역
        </caption>
        <thead>
          <tr class="text-left text-12 text-ink-mute">
            <th scope="col" class="py-1.5 font-normal">지급기준일</th>
            <th scope="col" class="py-1.5 font-normal">실지급일</th>
            <th scope="col" class="py-1.5 text-right font-normal">주당 분배금</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="payment in distributions.payments" :key="payment.recordDate">
            <td class="py-1.5 text-ink">{{ formatBaseDate(payment.recordDate) }}</td>
            <td class="py-1.5 text-ink">
              <BaseTooltip v-if="payment.payDate == null" :text="MISSING_HINT">{{
                MISSING
              }}</BaseTooltip>
              <template v-else>{{ formatBaseDate(payment.payDate) }}</template>
            </td>
            <td class="py-1.5 text-right font-semibold text-ink">
              <BaseTooltip v-if="payment.amountPerShare == null" :text="MISSING_HINT">{{
                MISSING
              }}</BaseTooltip>
              <template v-else>{{ formatDistributionAmount(payment.amountPerShare) }}</template>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-else data-testid="payments-empty" class="text-14 font-semibold text-ink">
        <template v-if="isNone">분배 없음</template>
        <BaseTooltip v-else :text="MISSING_HINT">{{ MISSING }}</BaseTooltip>
      </p>
    </div>
  </section>
</template>
