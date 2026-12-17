<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { ApiError, getErrorMessage } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseBadge from '@/shared/components/BaseBadge.vue'
import BaseChangeRate from '@/shared/components/BaseChangeRate.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseInfoTip from '@/shared/components/BaseInfoTip.vue'
import BaseRiskGauge from '@/shared/components/BaseRiskGauge.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import BaseTooltip from '@/shared/components/BaseTooltip.vue'
import {
  MISSING_HINT,
  formatBaseDate,
  formatLargeWon,
  formatWon,
  missingReasonText,
} from '@/shared/format'
import {
  EtfCompareCandidatesSection,
  EtfHoldingsSection,
  EtfDistributionsSection,
  etfDetailTags,
  feeItems,
  leverageGuide,
  priceLabel,
  returnPeriods,
  riskExplanation,
  useEtfCompareCandidates,
  useEtfDetail,
} from '@/features/etf'
import { EtfRatingSection } from '@/features/evaluation'
import { EtfInterestHeart } from '@/features/interest-etf'

/**
 * ETF 상세 (MVP-D01·D02·D03·D04·D05·D06·D07, 하트는 MVP-W01·W02). 공개 데이터 한 번 조회로 그리고, 평가는 따로 조회한다(회원별 값이 섞여서).
 * 화면 전체 조회 실패(오류 화면)와 일부 값 누락(그 자리만 결측 사유)을 나눈다.
 */
const route = useRoute()
const router = useRouter()
const toast = useToast()

const SOURCE_TEXT = '출처: 한국거래소 통계정보, 제로인(ETFro)'

const ticker = computed(() => String(route.params.ticker ?? ''))
const { data: etf, isPending, isError, error, refetch } = useEtfDetail(ticker)

const isNotFound = computed(
  () => isError.value && error.value instanceof ApiError && error.value.code === 'ETF_NOT_FOUND',
)
// 없는 코드는 안내 후 목록으로 보낸다 (MVP-D01)
watch(
  isNotFound,
  (notFound) => {
    if (!notFound) return
    toast.show(getErrorMessage(new ApiError(404, 'ETF_NOT_FOUND', [])))
    router.replace('/etfs')
  },
  { immediate: true },
)

const isDelisted = computed(() => etf.value?.listingStatus === 'DELISTED')
const delistedText = computed(() => {
  const on = etf.value?.delistedOn ?? null
  return on === null ? '상장폐지' : `상장폐지(${formatBaseDate(on)})`
})
// 비교 후보 ETF (CMP-03). 상장 ETF로 확인된 뒤에만 조회하고, 조회 실패면 영역만 숨긴다(상세의 다른 영역은 그대로)
const { data: compareCandidates, isError: isCompareCandidatesError } = useEtfCompareCandidates(
  ticker,
  computed(() => etf.value?.listingStatus === 'LISTED'),
)
const tags = computed(() => (etf.value ? etfDetailTags(etf.value) : []))
const price = computed(() => (etf.value ? priceLabel(etf.value.price) : null))
const periods = computed(() =>
  etf.value ? returnPeriods(etf.value.returns, etf.value.listedDate, etf.value.missingReasons) : [],
)
// 위험 수준이 없으면 게이지가 설명 없이 결측 표시만 하므로, 설명은 산출 방식과 계산 기간만 보고 골라도 된다.
// 대체 기준(SHORT_HISTORY)이면 계산 기간 날짜를 설명 뒤에 붙인다 (MVP-D05 보충)
const riskText = computed(() => {
  const risk = etf.value?.risk
  return riskExplanation(risk?.method ?? null, {
    start: risk?.calcPeriodStart ?? null,
    end: risk?.calcPeriodEnd ?? null,
  })
})
const leverageText = computed(() => leverageGuide(etf.value?.risk?.yieldMultiple ?? null))
const returnsBaseDate = computed(() => formatBaseDate(etf.value?.returns.baseDate ?? null))

// 비용 (MVP-D04): 총보수만 먼저 보이고 펼치면 합성총보수·거래비용. 세 값을 더하지 않는다
const feesExpanded = ref(false)
// 같은 화면에서 다른 ETF로 옮기면 다시 총보수만 보인다
watch(ticker, () => {
  feesExpanded.value = false
})
// 이전 API 응답에 비용 객체가 없으면 비용 영역을 표시하지 않는다
const feeDetails = computed(() => etf.value?.fees ?? null)
const fees = computed(() => {
  const detail = etf.value
  if (!detail?.fees) return []
  const items = feeItems(detail.fees, detail.missingReasons)
  return feesExpanded.value ? items : items.filter((item) => item.primary)
})
const feesBaseDate = computed(() => formatBaseDate(feeDetails.value?.baseDate ?? null))

/** 값이 없으면 결측 사유 문구, 사유가 없으면 미확인(`-`)과 '데이터 미확인' 툴팁 (ADR 0027) */
function cell(value: string | number | null, text: string, key: string) {
  if (value !== null) return { text, hint: null }
  const reason = etf.value?.missingReasons[key]
  return { text: missingReasonText(reason), hint: reason === undefined ? MISSING_HINT : null }
}

const info = computed(() => {
  const detail = etf.value
  if (!detail) return []
  return [
    {
      key: 'issuer',
      label: '운용사',
      tip: null,
      ...cell(detail.issuer, detail.issuer ?? '', 'issuer'),
    },
    {
      key: 'indexName',
      label: '기초지수',
      tip: 'ETF가 따라가는 지수예요. 이 지수의 움직임을 따라 ETF 가격이 오르내려요.',
      ...cell(detail.indexName, detail.indexName ?? '', 'indexName'),
    },
    ...(isDelisted.value
      ? []
      : [
          {
            key: 'netAssets',
            label: '순자산',
            tip: 'ETF가 가진 자산의 총액이에요. 한국거래소 공시값이에요.',
            ...cell(
              detail.price.netAssets,
              formatLargeWon(detail.price.netAssets),
              'price.netAssets',
            ),
          },
        ]),
    {
      key: 'listedDate',
      label: '상장일',
      tip: null,
      ...cell(detail.listedDate, formatBaseDate(detail.listedDate), 'listedDate'),
    },
  ]
})
const closePrice = computed(() =>
  etf.value
    ? cell(etf.value.price.closePrice, formatWon(etf.value.price.closePrice), 'price.closePrice')
    : null,
)
</script>

<template>
  <AppLayout tone="page">
    <div v-if="isPending" class="grid gap-3 py-4">
      <BaseSkeleton shape="text" :lines="4" />
    </div>

    <!-- 남은 데이터가 있어도 다시 조회가 실패하면 오류를 먼저 보여준다 -->
    <BaseErrorState v-else-if="isError && !isNotFound" @retry="refetch()" />

    <article v-else-if="etf" class="grid gap-6 py-4">
      <p data-testid="source" class="text-12 text-ink-mute">{{ SOURCE_TEXT }}</p>

      <!-- 상단: 이름·종목코드, 이름표 붙은 분류 태그, 가격 한 줄 (목업 상세) -->
      <header class="grid gap-3">
        <div data-testid="title" class="flex flex-wrap items-baseline gap-x-2 gap-y-1">
          <h1 class="text-20 font-black tracking-tighter text-ink desktop:text-24">
            {{ etf.name }}
          </h1>
          <span class="text-13 text-ink-mute tabular-nums">{{ etf.ticker }}</span>
          <!-- 관심 ETF 하트 (MVP-W01·W02). 상장폐지 ETF도 관심 등록할 수 있다 -->
          <span class="ml-auto self-center">
            <EtfInterestHeart :ticker="etf.ticker" />
          </span>
        </div>
        <ul class="flex flex-wrap items-center gap-1.5" aria-label="분류">
          <li v-for="tag in tags" :key="`${tag.kind}-${tag.text}`" :data-tag="tag.kind">
            <span
              :class="[
                'inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-12',
                tag.kind === 'theme' ? 'bg-brand-soft text-brand' : 'bg-surface text-ink',
              ]"
            >
              <em class="not-italic text-ink-mute">{{ tag.label }}</em>
              <BaseTooltip v-if="tag.missing" :text="MISSING_HINT">{{ tag.text }}</BaseTooltip>
              <span v-else class="font-semibold">{{ tag.text }}</span>
              <small v-if="tag.kind === 'theme'" class="text-12 text-ink-mute">서비스 분류</small>
            </span>
          </li>
          <li v-if="tags.some((t) => t.kind === 'theme')" class="flex items-center">
            <BaseInfoTip
              label="서비스 분류"
              text="상품명과 기초지수에 들어간 단어로 서비스가 붙인 테마예요. 검수하지 않은 값이에요."
            />
          </li>
        </ul>

        <p v-if="isDelisted" class="flex flex-wrap items-center gap-1.5 text-13 text-ink-mute">
          <BaseBadge data-testid="delisted" tone="neutral">{{ delistedText }}</BaseBadge>
          <span>기본 정보만 보여드려요</span>
        </p>

        <!-- 가격 (MVP-D02·D07). 상장폐지는 마지막 종가와 날짜만 -->
        <div data-area="price" class="flex flex-wrap items-center gap-x-2 gap-y-1">
          <strong class="text-24 font-black text-ink tabular-nums">
            <BaseTooltip v-if="closePrice?.hint" :text="closePrice.hint">{{
              closePrice.text
            }}</BaseTooltip>
            <template v-else>{{ closePrice?.text }}</template>
          </strong>
          <BaseChangeRate v-if="!isDelisted" :rate="price?.changeRate ?? null" />
          <span class="h-3 w-px bg-line" aria-hidden="true" />
          <span data-testid="price-date" class="text-12 text-ink-mute">{{ price?.dateText }}</span>
          <BaseBadge v-if="!isDelisted && price?.stale" tone="neutral">종가 미갱신</BaseBadge>
          <BaseBadge v-if="price?.delayed" data-testid="price-delayed">지연</BaseBadge>
        </div>
      </header>

      <!-- 가격 움직임: 기간 수익률 (MVP-D02)과 위험 수준 게이지 (MVP-D05). 상장폐지는 둘 다 숨긴다 -->
      <section
        v-if="!isDelisted"
        data-area="returns"
        aria-labelledby="ds-returns"
        class="grid gap-3"
      >
        <h2 id="ds-returns" class="text-18 font-extrabold text-ink">가격은 얼마나 움직였을까요?</h2>
        <div class="grid gap-3 rounded-xl bg-surface px-5 py-4">
          <div class="flex flex-wrap items-center gap-1.5">
            <h3 class="text-14 font-bold text-ink">기간 수익률</h3>
            <BaseInfoTip
              label="기간 수익률"
              text="그 기간 동안 받은 분배금을 다시 투자했다고 보고 계산한 수익률이에요."
            />
            <span class="text-12 text-ink-mute">분배금 재투자 기준</span>
            <span v-if="etf.returns.baseDate" class="text-12 text-ink-mute"
              >· {{ returnsBaseDate }} 기준</span
            >
            <BaseBadge v-if="etf.returns.delayed" data-testid="returns-delayed">지연</BaseBadge>
          </div>
          <dl class="grid grid-cols-2 gap-3 desktop:grid-cols-4">
            <div
              v-for="period in periods"
              :key="period.key"
              :data-period="period.key"
              :class="period.emphasized ? 'rounded-lg bg-brand-soft px-3 py-2' : 'px-3 py-2'"
            >
              <dt class="text-12 text-ink-mute">{{ period.label }}</dt>
              <dd
                :class="[
                  'tabular-nums text-ink',
                  period.emphasized ? 'text-18 font-black' : 'text-14 font-semibold',
                ]"
              >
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
        </div>

        <!-- 위험 수준 (MVP-D05): 게이지는 위험 수준이 없을 때 설명 없이 결측 표시만 한다 -->
        <div data-area="risk" class="grid gap-3 rounded-xl bg-surface px-5 py-4">
          <h3 class="text-14 font-bold text-ink">위험 수준</h3>
          <BaseRiskGauge
            variant="full"
            :risk-level="etf.risk?.riskLevel ?? null"
            :description="riskText?.text"
            :is-fallback="riskText?.isFallback ?? false"
            :missing-reason="etf.missingReasons?.riskLevel"
          />
          <p v-if="leverageText" class="flex">
            <BaseBadge data-testid="leverage-guide">{{ leverageText }}</BaseBadge>
          </p>
        </div>
      </section>

      <!-- 비용 (MVP-D04·D07). 기준일은 보수 기준일, 지연은 ETFro 수집으로 서버가 판단한다. 상장폐지는 숨긴다 -->
      <section
        v-if="!isDelisted && feeDetails"
        data-area="fees"
        aria-labelledby="ds-fees"
        class="grid gap-3"
      >
        <div class="flex flex-wrap items-center gap-1.5">
          <h2 id="ds-fees" class="text-18 font-extrabold text-ink">보유 비용은 얼마일까요?</h2>
          <span v-if="feeDetails.baseDate" class="text-12 text-ink-mute"
            >{{ feesBaseDate }} 기준</span
          >
          <BaseBadge v-if="feeDetails.delayed" data-testid="fees-delayed">지연</BaseBadge>
        </div>
        <div class="grid gap-3 rounded-xl bg-surface px-5 py-4">
          <dl id="ds-fees-items" class="grid grid-cols-1 gap-3 desktop:grid-cols-3">
            <div v-for="item in fees" :key="item.key" :data-fee="item.key">
              <dt class="flex items-center gap-1 text-12 text-ink-mute">
                {{ item.label }}
                <BaseInfoTip :label="item.label" :text="item.tip" />
              </dt>
              <dd
                :class="[
                  'tabular-nums text-ink',
                  item.primary ? 'text-18 font-black' : 'text-14 font-semibold',
                ]"
              >
                <BaseTooltip v-if="item.missing" :text="MISSING_HINT">{{ item.text }}</BaseTooltip>
                <template v-else>{{ item.text }}</template>
              </dd>
            </div>
          </dl>
          <button
            type="button"
            class="justify-self-start text-13 font-semibold text-ink-mute hover:text-ink"
            data-testid="fees-toggle"
            aria-controls="ds-fees-items"
            :aria-expanded="feesExpanded"
            @click="feesExpanded = !feesExpanded"
          >
            {{ feesExpanded ? '접기' : '자세히 보기' }}
          </button>
        </div>
      </section>

      <!-- 구성종목 (MVP-D03). 상장폐지는 숨긴다 -->
      <EtfHoldingsSection
        v-if="!isDelisted && etf.holdings"
        :key="etf.ticker"
        :holdings="etf.holdings"
      />

      <!-- 비교 후보 ETF (CMP-03). 상장폐지는 영역이 없다. 두 목록이 다 비면 컴포넌트가 아무것도 그리지 않는다 -->
      <EtfCompareCandidatesSection
        v-if="!isDelisted && compareCandidates && !isCompareCandidatesError"
        :base-ticker="etf.ticker"
        :candidates="compareCandidates"
      />

      <!-- 분배금 (MVP-D06). 상장폐지는 숨긴다 -->
      <EtfDistributionsSection
        v-if="!isDelisted && etf.distributions"
        :distributions="etf.distributions"
      />

      <!-- 평가 (MVP-D08·D09). 상장폐지는 버튼도 결과도 없다 -->
      <EtfRatingSection :ticker="etf.ticker" :is-delisted="isDelisted" />

      <section data-area="info" aria-labelledby="ds-info" class="grid gap-3">
        <h2 id="ds-info" class="text-18 font-extrabold text-ink">기본 정보</h2>
        <dl class="grid grid-cols-1 gap-3 rounded-xl bg-surface px-5 py-4 desktop:grid-cols-4">
          <div v-for="item in info" :key="item.key" :data-cell="item.key">
            <dt class="flex items-center gap-1 text-12 text-ink-mute">
              {{ item.label }}
              <BaseInfoTip v-if="item.tip" :label="item.label" :text="item.tip" />
            </dt>
            <dd class="text-14 font-semibold text-ink">
              <BaseTooltip v-if="item.hint" :text="item.hint">{{ item.text }}</BaseTooltip>
              <template v-else>{{ item.text }}</template>
            </dd>
          </div>
        </dl>
      </section>

      <footer data-testid="disclaimer" class="rounded-xl bg-page px-4 py-3 text-13 text-ink-mute">
        최종 판단은 직접 해주세요.
      </footer>
    </article>
  </AppLayout>
</template>
