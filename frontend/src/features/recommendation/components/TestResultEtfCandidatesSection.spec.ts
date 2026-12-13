import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import type { AiRecommendationCardItem } from '../types'
import TestResultEtfCandidatesSection from './TestResultEtfCandidatesSection.vue'

const etf = (ticker: string): AiRecommendationCardItem => ({
  ticker,
  name: `테스트ETF ${ticker}`,
  totalFee: 0.0005,
  riskLevel: 4,
  assetClass: 'STOCK',
  region: 'DOMESTIC',
  topHoldings: ['구성A'],
  dataBaseDate: '2026-12-10',
  missingReasons: {},
})

function render(props: {
  items?: AiRecommendationCardItem[] | null
  isPending?: boolean
  isError?: boolean
}) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/:p(.*)*', component: { template: '<div />' } }],
  })
  return mount(TestResultEtfCandidatesSection, {
    props: {
      typeName: '차곡차곡 수집가',
      items: props.items ?? null,
      isPending: props.isPending ?? false,
      isError: props.isError ?? false,
    },
    global: { plugins: [router] },
  })
}

const cards = (wrapper: ReturnType<typeof render>) =>
  wrapper.findAll('[data-testid="result-candidates"] ul > li')
const SOURCE = '출처: 한국거래소 통계정보, 제로인(ETFro)'

describe('결과 페이지 유형 기반 후보 (MVP-T05·L06)', () => {
  it('받은 순서대로 카드를 보여 주고 각 카드는 상세로 간다', () => {
    const wrapper = render({ items: [etf('000003'), etf('000001'), etf('000002')] })

    expect(cards(wrapper).map((li) => li.find('a').text())).toEqual([
      '테스트ETF 000003',
      '테스트ETF 000001',
      '테스트ETF 000002',
    ])
    expect(cards(wrapper)[0]!.find('a').attributes('href')).toBe('/etf/000003')
  })

  it('제목은 유형 이름 스타일 ETF이고 더 보기가 없다', () => {
    const wrapper = render({ items: [etf('000001')] })

    expect(wrapper.get('[data-testid="result-candidates"] h2').text()).toBe(
      '차곡차곡 수집가 스타일 ETF',
    )
    expect(wrapper.text()).not.toContain('더 보기')
  })

  it('카드 영역 위에 출처가 카드 수와 상관없이 한 번 나온다', () => {
    const wrapper = render({ items: [etf('000001'), etf('000002'), etf('000003')] })

    expect(wrapper.text().split(SOURCE)).toHaveLength(2)
    const html = wrapper.html()
    expect(html.indexOf(SOURCE)).toBeLessThan(html.indexOf('테스트ETF 000001'))
  })

  it('후보가 2개면 2개만 보여 준다', () => {
    expect(cards(render({ items: [etf('000001'), etf('000002')] }))).toHaveLength(2)
  })

  it('후보가 없으면 영역(제목·출처 포함)을 그리지 않는다', () => {
    const wrapper = render({ items: [] })

    expect(wrapper.find('[data-testid="result-candidates"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain(SOURCE)
  })

  it('불러오는 중에는 카드 자리를 비워 두지 않고 뼈대를 보여 준다', () => {
    const wrapper = render({ isPending: true })

    expect(wrapper.get('[data-testid="result-candidates"]').attributes('aria-busy')).toBe('true')
  })

  it('불러오지 못하면 다시 시도할 수 있다', async () => {
    const wrapper = render({ isError: true })

    await wrapper.get('[data-testid="result-candidates"] button').trigger('click')
    expect(wrapper.emitted('retry')).toHaveLength(1)
  })

  it('카드를 누르면 그 종목코드로 select를 한 번 알린다', async () => {
    const wrapper = render({ items: [etf('000001'), etf('000002')] })

    await cards(wrapper)[1]!.find('a').trigger('click')
    expect(wrapper.emitted('select')).toEqual([['000002']])
  })

  it('카드 안의 툴팁·ⓘ를 누른 것은 select로 알리지 않는다', async () => {
    const wrapper = render({ items: [etf('000001')] })

    await cards(wrapper)[0]!.find('[data-base-date]').trigger('click')
    await cards(wrapper)[0]!.find('button').trigger('click')
    expect(wrapper.emitted('select')).toBeUndefined()
  })
})
