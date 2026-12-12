import type { Meta, StoryObj } from '@storybook/vue3-vite'
import { aiRecommendationCardView } from '../aiRecommendationCardView'
import type { AiRecommendationCardItem } from '../types'
import AiRecommendationCardSection from './AiRecommendationCardSection.vue'

const etf = (ticker: string, overrides: Partial<AiRecommendationCardItem> = {}) => ({
  ticker,
  name: `테스트ETF ${ticker}`,
  totalFee: 0.0015,
  riskLevel: 4,
  assetClass: 'STOCK' as const,
  region: 'DOMESTIC' as const,
  topHoldings: ['테스트종목A', '테스트종목B', '테스트종목C'],
  dataBaseDate: '2026-12-10',
  missingReasons: {},
  ...overrides,
})
const ITEMS = [
  etf('000001'),
  etf('000002', { riskLevel: 3, region: 'US' }),
  etf('000003', { riskLevel: 6, assetClass: 'BOND', region: null, topHoldings: [] }),
]

const meta = {
  title: '추천/AI 추천 카드',
  component: AiRecommendationCardSection,
  args: {
    view: aiRecommendationCardView({
      hasRecommendationFactor: true,
      hasRiskProfile: true,
      interestEtfStatus: 'REFLECTED',
      items: ITEMS,
    }),
    isPending: false,
    isError: false,
    resultPath: '/test/result',
  },
} satisfies Meta<typeof AiRecommendationCardSection>
export default meta
type Story = StoryObj<typeof meta>
export const Cards: Story = { name: '유형과 관심 ETF 반영' }
export const Pending: Story = {
  name: '관심 ETF 반영 대기',
  args: {
    view: aiRecommendationCardView({
      hasRecommendationFactor: true,
      hasRiskProfile: true,
      interestEtfStatus: 'INTEREST_ETF_PENDING',
      items: ITEMS.slice(0, 2),
    }),
  },
}
export const TestGuide: Story = {
  name: '테스트 안내',
  args: {
    view: aiRecommendationCardView({
      hasRecommendationFactor: false,
      hasRiskProfile: false,
      interestEtfStatus: 'NO_INTEREST_ETF',
      items: [],
    }),
  },
}
export const Loading: Story = { name: '불러오는 중', args: { view: null, isPending: true } }
export const Failed: Story = { name: '실패', args: { view: null, isError: true } }
export const Searching: Story = { name: '검색 중', args: { q: 'KODEX' } }
export const SearchingTestGuide: Story = {
  name: '검색 중 테스트 안내',
  args: { ...TestGuide.args, q: 'KODEX' },
}
