import type { Meta, StoryObj } from '@storybook/vue3-vite'
import type { SearchInterpretation } from '../types'
import EtfSearchStatus from './EtfSearchStatus.vue'

/** 자연어 검색의 해석. 칩 ✕를 누르면 그 조건이 conditions에서 빠진 응답이 온다 (MVP-L10) */
const interpretation = (overrides: Partial<SearchInterpretation> = {}): SearchInterpretation => ({
  searchIntent: 'ETF_SEARCH',
  conditions: [
    { key: 'theme', value: '반도체' },
    { key: 'riskLevel', value: '4' },
    { key: 'currencyHedged', value: 'true' },
    { key: 'distributionRate', value: null },
  ],
  hasRemainingMeaning: false,
  interpretationKey: 'story-key',
  ...overrides,
})

const meta = {
  title: 'ETF/검색 중 목록 상단',
  component: EtfSearchStatus,
  args: { q: '배당 많이 주는 반도체', totalCount: 12, interpretation: null, droppedCount: 0 },
} satisfies Meta<typeof EtfSearchStatus>
export default meta
type Story = StoryObj<typeof meta>

/** 종목 검색. 칩 없이 "'OO' 검색 결과 N개" (MVP-S02) */
export const SymbolSearch: Story = {
  name: '종목 검색',
  args: { q: '채권', totalCount: 37 },
}

/** 자연어 검색. "'OO' 뜻으로 찾은 결과 N개"와 해석 조건 칩 */
export const NaturalLanguage: Story = {
  name: '자연어 검색',
  args: { interpretation: interpretation() },
}

/** 칩 일부를 뺀 뒤 */
export const SomeDropped: Story = {
  name: '조건 일부 뺌',
  args: {
    interpretation: interpretation({ conditions: [{ key: 'distributionRate', value: null }] }),
    droppedCount: 3,
  },
}

/** 칩을 모두 뺐고 남은 의미가 없다. 목록을 좁히지 않는다 */
export const AllDropped: Story = {
  name: '조건 모두 뺌',
  args: { interpretation: interpretation({ conditions: [] }), droppedCount: 4, totalCount: 1191 },
}

/** ETF를 찾는 검색이 아니다(searchIntent OTHER). 안내와 검색창 예시 */
export const NotEtfSearch: Story = {
  name: 'ETF 검색 아님',
  args: {
    q: 'ETF가 뭐야?',
    interpretation: interpretation({ searchIntent: 'OTHER', conditions: [] }),
  },
}
