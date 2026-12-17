import type { Meta, StoryObj } from '@storybook/vue3-vite'

import BaseEmptyState from '@/shared/components/BaseEmptyState.vue'

import { compareFixture, delistedCompareFixture, sparseCompareFixture } from '../compareFixture'
import CompareSearchBox from './CompareSearchBox.vue'
import CompareTable, { type CompareColumn } from './CompareTable.vue'

const ready = (etf: ReturnType<typeof compareFixture>): CompareColumn => ({
  ticker: etf.ticker,
  etf,
  status: 'ready',
})

const A = compareFixture('00000A', { name: '테스트ETF 미국대표지수 환노출 아주 긴 이름' })
const B = compareFixture('00000B', {
  name: '테스트ETF 미국대표지수 환헤지',
  currencyHedged: true,
  price: { ...compareFixture('00000B').price, netAssets: 120_000_000_000, closePrice: 9_850 },
  fees: { ...compareFixture('00000B').fees, totalFee: 0.0009, baseDate: '2026-10-31' },
})

/**
 * ETF 비교 화면 (CMP-01·02). 화면처럼 위에 담기 검색 바를 두고 아래에 비교 표를 그린다.
 * 모바일(375px)에서는 항목 이름이 두 값 위로 올라가고 ETF 이름 머리가 위에 고정된다. 뷰포트를 바꿔 확인한다.
 */
const meta = {
  title: 'ETF 비교/비교 화면',
  component: CompareTable,
  args: { columns: [] },
  parameters: { backgrounds: { default: 'page' } },
  render: (args) => ({
    components: { BaseEmptyState, CompareSearchBox, CompareTable },
    setup: () => ({ args }),
    template: `<div class="grid max-w-5xl gap-4">
      <div class="grid gap-1.5 desktop:max-w-md">
        <CompareSearchBox :codes="args.columns.map((c) => c.ticker)" :disabled="args.columns.length >= 2" />
        <p v-if="args.columns.length >= 2" class="text-13 text-ink-mute">한 번에 2개까지 비교할 수 있어요. 하나를 빼 주세요</p>
      </div>
      <BaseEmptyState v-if="args.columns.length === 0" title="비교할 ETF 2개를 골라 주세요"
        description="검색해서 담으면 비용·규모·위험·수익률을 나란히 볼 수 있어요" />
      <CompareTable v-else :columns="args.columns" />
    </div>`,
  }),
} satisfies Meta<typeof CompareTable>
export default meta
type Story = StoryObj<typeof meta>

/** 0개: 검색 바와 안내 */
export const Empty: Story = { name: '0개' }

/** 1개: 절반 너비 열 하나와 '하나 더 고르면 비교할 수 있어요' */
export const One: Story = { name: '1개', args: { columns: [ready(A)] } }

/** 2개: 순자산총액이 큰 쪽 '더 큼', 총보수가 낮은 쪽 '더 낮음'. 보수 기준일이 달라 각 값 옆에 날짜가 붙는다 */
export const Two: Story = { name: '2개', args: { columns: [ready(A), ready(B)] } }

/** 상장폐지 열: '상장폐지(폐지일)'과 기본 정보·마지막 종가만, 나머지는 '-'. 더 큼·더 낮음을 붙이지 않는다 */
export const WithDelisted: Story = {
  name: '상장폐지 열 포함',
  args: { columns: [ready(delistedCompareFixture('00000D')), ready(A)] },
}

/** 결측 많은 ETF: 미확인은 '-'와 '데이터 미확인' 툴팁, 미공개·해당 없음·확인 중은 사유 문구 */
export const Sparse: Story = {
  name: '결측 많은 ETF',
  args: { columns: [ready(A), ready(sparseCompareFixture('00000S'))] },
}

/** 조회 중인 열과 불러오지 못한 열 */
export const Loading: Story = {
  name: '조회 중·실패',
  args: {
    columns: [
      { ticker: '00000P', etf: null, status: 'pending' },
      { ticker: '00000E', etf: null, status: 'error' },
    ],
  },
}
