<script lang="ts">
import type { EtfDetail } from '@/features/etf'

/** 비교 열 하나. 상세 조회 상태를 그대로 받는다 */
export type CompareColumn = {
  ticker: string
  etf: EtfDetail | null
  status: 'pending' | 'error' | 'ready'
}
</script>

<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'

import BaseBadge from '@/shared/components/BaseBadge.vue'
import BaseChangeRate from '@/shared/components/BaseChangeRate.vue'
import BaseRiskGauge from '@/shared/components/BaseRiskGauge.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import BaseTooltip from '@/shared/components/BaseTooltip.vue'
import {
  MISSING,
  MISSING_HINT,
  formatBaseDate,
  formatFeeRate,
  formatLargeWon,
  formatPercent,
  formatWon,
  missingReasonText,
} from '@/shared/format'
import {
  distributionFrequencyLabel,
  etfDetailTags,
  etfLeverageBadge,
  returnPeriods,
} from '@/features/etf'

import { compareBaseDates } from '../compareBaseDates'
import { COMPARE_MAX } from '../compareCodes'
import { compareMarks } from '../compareMarks'

/**
 * ETF 비교 표 (CMP-01·02). ETF 하나가 세로 열 하나이고 두 열은 반반이다.
 * 데스크톱은 항목 이름을 왼쪽 열에, 모바일은 두 값 위 한 줄에 두고 ETF 이름 머리를 상단에 고정한다.
 * 상장폐지 열은 '상장폐지(폐지일)'과 기본 정보·마지막 종가만 보이고 나머지는 `-`다.
 */
const props = defineProps<{ columns: CompareColumn[] }>()
const emit = defineEmits<{ remove: [ticker: string]; retry: [ticker: string] }>()

const SOURCE_TEXT = '출처: 한국거래소 통계정보, 제로인(ETFro)'
/** 상위 구성종목 수 (CMP-02) */
const HOLDING_COUNT = 5

type Cell = { text: string; hint: string | null }

/** 값이 없으면 결측 사유 문구, 사유가 없으면 미확인(`-`)과 '데이터 미확인' 툴팁 (ADR 0027, 상세와 같다) */
function cell(etf: EtfDetail, value: unknown, text: string, key: string): Cell {
  if (value !== null) return { text, hint: null }
  const reason = etf.missingReasons[key]
  return { text: missingReasonText(reason), hint: reason === undefined ? MISSING_HINT : null }
}

const views = computed(() => {
  const ready = props.columns.map((c) => (c.status === 'ready' ? c.etf : null))
  const markInput = (etf: EtfDetail | null) =>
    etf && {
      netAssets: etf.price.netAssets,
      totalFee: etf.fees.totalFee,
      delisted: etf.listingStatus === 'DELISTED',
    }
  const marks = compareMarks(markInput(ready[0] ?? null), markInput(ready[1] ?? null))
  return props.columns.map((column, i) => {
    const etf = ready[i] ?? null
    if (!etf) return { column, etf: null, index: i }
    const delisted = etf.listingStatus === 'DELISTED'
    return {
      column,
      etf,
      index: i,
      delisted,
      delistedText:
        etf.delistedOn === null ? '상장폐지' : `상장폐지(${formatBaseDate(etf.delistedOn)})`,
      tags: etfDetailTags(etf),
      leverage: etfLeverageBadge(etf.risk.yieldMultiple),
      closePrice: cell(
        etf,
        etf.price.closePrice,
        formatWon(etf.price.closePrice),
        'price.closePrice',
      ),
      netAssets: cell(
        etf,
        etf.price.netAssets,
        formatLargeWon(etf.price.netAssets),
        'price.netAssets',
      ),
      netAssetsMark: marks.netAssets[i] ?? null,
      totalFee: cell(etf, etf.fees.totalFee, formatFeeRate(etf.fees.totalFee), 'fees.totalFee'),
      totalFeeMark: marks.totalFee[i] ?? null,
      returns: returnPeriods(etf.returns, etf.listedDate, etf.missingReasons).filter(
        (p) => p.key !== 'twoYear',
      ),
      frequency: distributionFrequencyLabel(etf.distributions.frequency),
      distributionRate: cell(
        etf,
        etf.distributions.rate,
        formatPercent(etf.distributions.rate),
        'distributions.rate',
      ),
      info: [
        { key: 'issuer', label: '운용사', ...cell(etf, etf.issuer, etf.issuer ?? '', 'issuer') },
        {
          key: 'indexName',
          label: '기초지수',
          ...cell(etf, etf.indexName, etf.indexName ?? '', 'indexName'),
        },
        {
          key: 'listedDate',
          label: '상장일',
          ...cell(etf, etf.listedDate, formatBaseDate(etf.listedDate), 'listedDate'),
        },
      ],
      holdings: [...etf.holdings.items].sort((a, b) => a.rank - b.rank).slice(0, HOLDING_COUNT),
    }
  })
})

type RowKey =
  | 'head'
  | 'price'
  | 'netAssets'
  | 'totalFee'
  | 'risk'
  | 'returns'
  | 'distributions'
  | 'info'
  | 'holdings'
  | 'actions'

/** 영역별 기준일. 상장폐지 열은 그 영역이 `-`라 빼고 견준다 (CMP-02 보충) */
const BASE_DATE: Partial<Record<RowKey, (etf: EtfDetail) => string | null>> = {
  price: (etf) => etf.price.baseDate,
  totalFee: (etf) => etf.fees.baseDate,
  returns: (etf) => etf.returns.baseDate,
  distributions: (etf) => etf.distributions.baseDate,
  holdings: (etf) => etf.holdings.baseDate,
}

/**
 * 영역별 '지연' (MVP-D07). 서버가 영역마다 판단해 내려준다.
 * 가격은 종가 미갱신이면 '지연' 대신 '종가 미갱신'만 보인다(MVP-D02)
 */
const DELAYED: Partial<Record<RowKey, (etf: EtfDetail) => boolean>> = {
  price: (etf) => etf.price.delayed && !etf.price.stale,
  totalFee: (etf) => etf.fees.delayed,
  returns: (etf) => etf.returns.delayed,
  distributions: (etf) => etf.distributions.delayed,
  holdings: (etf) => etf.holdings.delayed,
}

/** CMP-02 순서 */
const ROWS: { key: RowKey; label: string }[] = [
  { key: 'head', label: '' },
  { key: 'price', label: '종가·등락률' },
  { key: 'netAssets', label: '순자산총액' },
  { key: 'totalFee', label: '총보수' },
  { key: 'risk', label: '위험 수준' },
  { key: 'returns', label: '수익률' },
  { key: 'distributions', label: '분배' },
  { key: 'info', label: '기본 정보' },
  { key: 'holdings', label: '상위 구성종목' },
  { key: 'actions', label: '' },
]

const rows = computed(() =>
  ROWS.map((row) => {
    const isDelayed = DELAYED[row.key]
    // 상장폐지 열은 가격 말고는 '-'라 지연을 붙이지 않는다
    const delayed = views.value.map(
      (v) => !!v.etf && !!isDelayed && !(v.delisted && row.key !== 'price') && isDelayed(v.etf),
    )
    const pick = BASE_DATE[row.key]
    if (!pick) return { ...row, delayed, shared: null, perColumn: views.value.map(() => null) }
    // 날짜를 견줄 열: 조회가 끝났고, 상장폐지라 '-'로 둔 영역이 아닌 열 (종가는 상장폐지도 마지막 날짜를 보인다)
    const live = views.value.filter((v) => v.etf && (row.key === 'price' || !v.delisted))
    const dates = compareBaseDates(live.map((v) => pick(v.etf!)))
    const perColumn = views.value.map((v) => {
      const at = live.indexOf(v)
      return at < 0 ? null : (dates.perColumn[at] ?? null)
    })
    return { ...row, delayed, shared: dates.shared, perColumn }
  }),
)

/**
 * 상단 'M월 D일 종가 기준'. 두 열의 종가 날짜가 다르면 늦은 날짜를 쓰고, 다른 날짜는 열 옆에 보인다.
 * 상장폐지 열의 마지막 종가일은 빼고 정한다(영역별 기준일 비교와 같다). 상장폐지 열만 있으면 출처만 보인다
 */
const topBaseDate = computed(() => {
  const dates = views.value
    .filter((v) => !v.delisted)
    .map((v) => v.etf?.price.baseDate ?? null)
    .filter((d): d is string => d !== null)
    .sort()
  const latest = dates.at(-1) ?? null
  return latest === null ? null : `${formatBaseDate(latest, { style: 'short' })} 종가 기준`
})

const hasEmptySlot = computed(() => props.columns.length < COMPARE_MAX)
/** 결측 표시 대신 '-'만 두는 칸 (상장폐지 열) */
const DASH = MISSING
</script>

<template>
  <section data-testid="compare-table" aria-label="ETF 비교" class="grid gap-3">
    <p data-testid="compare-base" class="text-12 text-ink-mute">
      <template v-if="topBaseDate">{{ topBaseDate }} · </template>{{ SOURCE_TEXT }}
    </p>

    <div class="grid rounded-xl bg-surface px-4 desktop:px-6">
      <div
        v-for="(row, r) in rows"
        :key="row.key"
        :data-row="row.key"
        :class="[
          'py-3 desktop:flex desktop:gap-4',
          r < rows.length - 1 ? 'border-b border-line-soft' : '',
          row.key === 'head' ? 'sticky top-0 z-10 bg-surface desktop:static' : '',
        ]"
      >
        <div
          data-row-label
          :class="[
            'mb-2 flex-wrap items-baseline gap-x-1.5 text-12 text-ink-mute desktop:mb-0 desktop:flex desktop:w-40 desktop:flex-none desktop:flex-col desktop:items-start',
            row.label === '' ? 'hidden' : 'flex',
          ]"
        >
          <span v-if="row.label" class="font-semibold text-ink-label">{{ row.label }}</span>
          <span v-if="row.shared">{{ row.shared }}</span>
        </div>

        <div class="grid min-w-0 flex-1 grid-cols-2 gap-3">
          <div
            v-for="view in views"
            :key="view.column.ticker"
            data-cell
            :data-column-head="row.key === 'head' ? view.column.ticker : undefined"
            class="min-w-0 text-14 text-ink"
          >
            <!-- 머리: 이름·코드·분류 태그·레버리지·인버스 배지·✕ -->
            <template v-if="row.key === 'head'">
              <div class="flex items-start gap-2">
                <div class="grid min-w-0 flex-1 gap-1">
                  <template v-if="view.etf">
                    <strong class="line-clamp-2 text-15 font-extrabold break-keep text-ink">{{
                      view.etf.name
                    }}</strong>
                    <span class="text-12 text-ink-mute tabular-nums">{{ view.etf.ticker }}</span>
                  </template>
                  <template v-else-if="view.column.status === 'pending'">
                    <BaseSkeleton shape="text" :lines="2" />
                  </template>
                  <template v-else>
                    <span class="text-13 text-ink-mute">정보를 불러오지 못했어요</span>
                    <button
                      type="button"
                      class="justify-self-start text-13 font-semibold text-ink-mute underline hover:text-ink"
                      @click="emit('retry', view.column.ticker)"
                    >
                      다시 시도
                    </button>
                  </template>
                </div>
                <button
                  type="button"
                  data-testid="compare-remove"
                  :aria-label="`${view.etf?.name ?? view.column.ticker} 비교에서 빼기`"
                  class="flex size-7 flex-none items-center justify-center rounded-full text-ink-mute hover:bg-sunken hover:text-ink focus-visible:outline-2 focus-visible:outline-focus"
                  @click="emit('remove', view.column.ticker)"
                >
                  <svg aria-hidden="true" viewBox="0 0 16 16" class="size-3.5">
                    <path
                      d="m4 4 8 8M12 4l-8 8"
                      stroke="currentColor"
                      stroke-width="1.8"
                      stroke-linecap="round"
                    />
                  </svg>
                </button>
              </div>
              <ul v-if="view.etf" class="mt-2 flex flex-wrap gap-1" aria-label="분류">
                <li
                  v-for="tag in view.tags"
                  :key="`${tag.kind}-${tag.text}`"
                  :class="[
                    'rounded-full px-2 py-0.5 text-12',
                    tag.kind === 'theme' ? 'bg-brand-soft text-brand' : 'bg-sunken text-ink-label',
                  ]"
                >
                  <BaseTooltip v-if="tag.missing" :text="MISSING_HINT">{{ tag.text }}</BaseTooltip>
                  <template v-else>{{ tag.text }}</template>
                </li>
                <li v-if="view.leverage">
                  <BaseBadge>{{ view.leverage }}</BaseBadge>
                </li>
                <li v-if="view.delisted">
                  <BaseBadge data-testid="delisted" tone="neutral">{{
                    view.delistedText
                  }}</BaseBadge>
                </li>
              </ul>
            </template>

            <template v-else-if="!view.etf" />

            <!-- 종가·등락률. 상장폐지는 마지막 종가와 날짜만 -->
            <template v-else-if="row.key === 'price'">
              <div class="flex flex-wrap items-center gap-x-1.5 gap-y-0.5">
                <strong class="text-16 font-black tabular-nums">
                  <BaseTooltip v-if="view.closePrice.hint" :text="view.closePrice.hint">{{
                    view.closePrice.text
                  }}</BaseTooltip>
                  <template v-else>{{ view.closePrice.text }}</template>
                </strong>
                <BaseChangeRate
                  v-if="!view.delisted && !view.etf.price.stale"
                  :rate="view.etf.price.changeRate"
                />
                <BaseBadge v-if="!view.delisted && view.etf.price.stale" tone="neutral"
                  >종가 미갱신</BaseBadge
                >
              </div>
            </template>

            <template v-else-if="view.delisted && row.key !== 'info' && row.key !== 'actions'">{{
              DASH
            }}</template>

            <template v-else-if="row.key === 'netAssets'">
              <span class="font-semibold tabular-nums">
                <BaseTooltip v-if="view.netAssets.hint" :text="view.netAssets.hint">{{
                  view.netAssets.text
                }}</BaseTooltip>
                <template v-else>{{ view.netAssets.text }}</template>
              </span>
              <span v-if="view.netAssetsMark" data-mark class="ml-1.5 text-12 text-ink-mute">{{
                view.netAssetsMark
              }}</span>
            </template>

            <template v-else-if="row.key === 'totalFee'">
              <span class="font-semibold tabular-nums">
                <BaseTooltip v-if="view.totalFee.hint" :text="view.totalFee.hint">{{
                  view.totalFee.text
                }}</BaseTooltip>
                <template v-else>{{ view.totalFee.text }}</template>
              </span>
              <span v-if="view.totalFeeMark" data-mark class="ml-1.5 text-12 text-ink-mute">{{
                view.totalFeeMark
              }}</span>
            </template>

            <template v-else-if="row.key === 'risk'">
              <BaseRiskGauge
                variant="short"
                :risk-level="view.etf.risk.riskLevel"
                :missing-reason="view.etf.missingReasons.riskLevel"
              />
            </template>

            <template v-else-if="row.key === 'returns'">
              <dl class="grid gap-1">
                <div v-for="period in view.returns" :key="period.key" class="flex gap-2">
                  <dt class="w-10 flex-none text-12 text-ink-mute">{{ period.label }}</dt>
                  <dd class="font-semibold tabular-nums">
                    <BaseTooltip v-if="period.missing" :text="MISSING_HINT">{{
                      period.text
                    }}</BaseTooltip>
                    <template v-else>{{ period.text }}</template>
                    <span v-if="period.listedNote" class="ml-1 text-12 font-normal text-ink-mute">{{
                      period.listedNote
                    }}</span>
                  </dd>
                </div>
              </dl>
            </template>

            <template v-else-if="row.key === 'distributions'">
              <dl class="grid gap-1">
                <div class="flex gap-2">
                  <dt class="w-10 flex-none text-12 text-ink-mute">주기</dt>
                  <dd class="font-semibold">{{ view.frequency ?? DASH }}</dd>
                </div>
                <div class="flex gap-2">
                  <dt class="w-10 flex-none text-12 text-ink-mute">분배율</dt>
                  <dd class="font-semibold tabular-nums">
                    <BaseTooltip
                      v-if="view.distributionRate.hint"
                      :text="view.distributionRate.hint"
                      >{{ view.distributionRate.text }}</BaseTooltip
                    >
                    <template v-else>{{ view.distributionRate.text }}</template>
                  </dd>
                </div>
              </dl>
            </template>

            <template v-else-if="row.key === 'info'">
              <dl class="grid gap-1.5">
                <div v-for="item in view.info" :key="item.key">
                  <dt class="text-12 text-ink-mute">{{ item.label }}</dt>
                  <dd class="font-semibold break-keep">
                    <BaseTooltip v-if="item.hint" :text="item.hint">{{ item.text }}</BaseTooltip>
                    <template v-else>{{ item.text }}</template>
                  </dd>
                </div>
              </dl>
            </template>

            <template v-else-if="row.key === 'holdings'">
              <BaseTooltip v-if="view.holdings.length === 0" :text="MISSING_HINT">{{
                DASH
              }}</BaseTooltip>
              <ol v-else class="grid gap-1">
                <li
                  v-for="item in view.holdings"
                  :key="item.rank"
                  class="flex justify-between gap-2 text-13"
                >
                  <span class="min-w-0 truncate">{{ item.name ?? DASH }}</span>
                  <span class="flex-none text-ink-mute tabular-nums">{{
                    formatPercent(item.weight, { missing: missingReasonText('UNDISCLOSED') })
                  }}</span>
                </li>
              </ol>
            </template>

            <template v-else-if="row.key === 'actions'">
              <RouterLink
                :to="`/etf/${view.etf.ticker}`"
                class="inline-flex h-9 items-center rounded-lg border border-line px-3 text-13 font-semibold text-ink hover:bg-sunken focus-visible:outline-2 focus-visible:outline-focus"
                >상세 보기</RouterLink
              >
            </template>

            <!-- 두 열의 기준일이 다르면 각 값 옆에 둔다 (CMP-02 보충). 지연은 그 ETF 값 옆에 붙인다 (MVP-D07) -->
            <span
              v-if="row.perColumn[view.index] || row.delayed[view.index]"
              class="mt-1 flex flex-wrap items-center gap-1.5 text-12 text-ink-mute"
            >
              <span v-if="row.perColumn[view.index]" data-base-date>{{
                row.perColumn[view.index]
              }}</span>
              <BaseBadge v-if="row.delayed[view.index]" data-delayed>지연</BaseBadge>
            </span>
          </div>

          <!-- 1개면 절반 너비 열 하나만 두고 남은 자리에 안내한다 -->
          <div
            v-if="hasEmptySlot && row.key === 'head'"
            data-testid="compare-empty-slot"
            class="flex items-center rounded-lg border border-dashed border-line px-3 py-2 text-13 text-ink-mute"
          >
            하나 더 고르면 비교할 수 있어요
          </div>
          <div v-else-if="hasEmptySlot" aria-hidden="true" />
        </div>
      </div>
    </div>

    <footer data-testid="disclaimer" class="rounded-xl bg-page px-4 py-3 text-13 text-ink-mute">
      최종 판단은 직접 해주세요.
    </footer>
  </section>
</template>
