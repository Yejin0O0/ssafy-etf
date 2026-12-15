import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import type { components } from '@/shared/api/schema'
import type { EtfListItem } from '../types'
import EtfListRow from './EtfListRow.vue'

const item: EtfListItem = {
  ticker: '000001',
  name: '테스트ETF 미국주식',
  assetClass: 'STOCK',
  region: 'US',
  yieldMultiple: 1,
  shortTermCash: false,
  riskLevel: 4,
  totalFee: 0.0015,
  netAssets: 123_400_000_000,
  closePrice: 10_235,
  changeRate: -0.0045,
  tradeValue: 188_500_000_000,
  stale: false,
  missingReasons: {},
  matchType: null,
}

function render(etf: Partial<EtfListItem> = {}, extra: { tradeValue?: number | null } = {}) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/:path(.*)*', component: { template: '<div />' } }],
  })
  return mount(EtfListRow, {
    props: { etf: { ...item, ...etf }, ...extra },
    global: { plugins: [router] },
  })
}

describe('ETF 목록 행', () => {
  it('종목명·종목코드·분류 태그·위험 수준·총보수·순자산총액·현재가·등락률을 보여준다', () => {
    const text = render().text()
    expect(text).toContain('테스트ETF 미국주식')
    expect(text).toContain('000001')
    expect(text).toContain('주식·미국')
    // API 코드 값을 그대로 보이지 않는다
    expect(text).not.toContain('STOCK')
    expect(text).toContain('변동')
    expect(text).toContain('보통')
    expect(text).toContain('0.15%')
    expect(text).toContain('1,234억 원')
    expect(text).toContain('10,235원')
    expect(text).toContain('−0.45%')
  })

  it('값이 없는 칸은 -로 보여준다', () => {
    const row = render({
      assetClass: null,
      region: null,
      riskLevel: null,
      totalFee: null,
      netAssets: null,
      closePrice: null,
      changeRate: null,
    })
    expect(row.text()).toContain('테스트ETF 미국주식')
    // 분류 태그·위험 수준·총보수·순자산총액·현재가·등락률 여섯 칸
    expect(
      row.findAll('[role="tooltip"]').filter((t) => t.text() === '데이터 미확인'),
    ).toHaveLength(6)
    expect(row.text()).not.toContain('NaN')
  })

  it('주식인데 투자 지역이 없으면 분류 태그 주식·-에 데이터 미확인 툴팁을 붙인다', () => {
    const row = render({ region: null })
    expect(row.text()).toContain('주식·-')
    expect(row.findAll('[role="tooltip"]').map((t) => t.text())).toContain('데이터 미확인')
  })

  it('위험 수준 결측 사유가 확인 중이면 변동 확인 중으로 보여준다', () => {
    const row = render({ riskLevel: null, missingReasons: { riskLevel: 'CHECKING' } })
    expect(row.text()).toContain('변동 확인 중')
  })

  it('종가 미갱신 ETF는 배지를 붙이고 마지막 종가를 보여주며 등락률은 -다', () => {
    const row = render({ stale: true, closePrice: 9_870, changeRate: null })
    expect(row.text()).toContain('종가 미갱신')
    expect(row.text()).toContain('9,870원')
    expect(row.get('[data-cell="changeRate"]').text()).toContain('-')
    expect(row.get('[data-cell="changeRate"]').text()).not.toContain('%')
  })

  // 거래대금은 거래대금순으로 정렬했을 때만 열로 보여준다. 단위는 순자산총액과 같다 (MVP-L01 보충)
  it('거래대금을 넘기면 거래대금 열을 억 원 단위로 보여준다', () => {
    const cell = render({}, { tradeValue: 188_500_000_000 }).get('[data-cell="tradeValue"]')
    expect(cell.text()).toContain('거래대금')
    expect(cell.text()).toContain('1,885억 원')
  })

  it('거래대금을 넘기지 않으면 거래대금 열이 없다', () => {
    expect(render().find('[data-cell="tradeValue"]').exists()).toBe(false)
  })

  it('거래대금이 비어 있으면 -에 데이터 미확인 툴팁을 붙인다', () => {
    const cell = render({}, { tradeValue: null }).get('[data-cell="tradeValue"]')
    expect(cell.text()).toContain('-')
    expect(cell.find('[role="tooltip"]').text()).toBe('데이터 미확인')
  })

  it('종가 미갱신 ETF는 거래대금 값이 와도 -다', () => {
    const cell = render({ stale: true }, { tradeValue: 5_000 }).get('[data-cell="tradeValue"]')
    expect(cell.text()).toContain('-')
    expect(cell.text()).not.toContain('원')
  })

  it('종가가 최신인 ETF에는 종가 미갱신 배지가 없다', () => {
    expect(render().text()).not.toContain('종가 미갱신')
  })

  it('추종 배수가 2인 ETF에 레버리지 배지를 붙인다', () => {
    expect(render({ yieldMultiple: 2 }).text()).toContain('레버리지')
  })

  it('추종 배수가 음수인 ETF에 인버스 배지를 붙인다', () => {
    expect(render({ yieldMultiple: -1 }).text()).toContain('인버스')
  })

  it('행 링크는 종목코드 앞자리 0을 유지한 ETF 상세 주소다', () => {
    expect(render().get('a').attributes('href')).toBe('/etf/000001')
  })

  it('찜 버튼과 찜 표시가 없다', () => {
    const row = render()
    expect(row.find('[aria-label="관심 ETF 찜"]').exists()).toBe(false)
    expect(row.find('[aria-pressed]').exists()).toBe(false)
  })

  it('관심 ETF 목록 행도 같은 행으로 그릴 수 있다', () => {
    const interest: components['schemas']['InterestEtfListItem'] = {
      ...item,
      delisted: false,
      addedAt: '2026-12-01T09:00:00+09:00',
    }
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: '/:path(.*)*', component: { template: '<div />' } }],
    })
    const row = mount(EtfListRow, { props: { etf: interest }, global: { plugins: [router] } })
    expect(row.text()).toContain('1,234억 원')
  })

  describe('관심 ETF 목록의 상장폐지 행 (MVP-W03)', () => {
    function renderDelisted(etf: Partial<EtfListItem> = {}) {
      const router = createRouter({
        history: createMemoryHistory(),
        routes: [{ path: '/:path(.*)*', component: { template: '<div />' } }],
      })
      return mount(EtfListRow, {
        props: { etf: { ...item, ...etf }, delisted: true },
        global: { plugins: [router] },
      })
    }

    it('상장폐지 배지를 보여 주고 지난 위험 수준·총보수·순자산총액·현재가·등락률은 숨긴다', () => {
      const text = renderDelisted().text()
      expect(text).toContain('상장폐지')
      expect(text).not.toContain('변동')
      expect(text).not.toContain('0.15%')
      expect(text).not.toContain('1,234억 원')
      expect(text).not.toContain('10,235원')
      expect(text).not.toContain('−0.45%')
    })

    it('종가 미갱신이어도 종가 미갱신 배지를 붙이지 않는다', () => {
      expect(renderDelisted({ stale: true }).text()).not.toContain('종가 미갱신')
    })

    it('행 링크는 그 ETF의 상세 주소다', () => {
      expect(renderDelisted().get('a').attributes('href')).toBe('/etf/000001')
    })
  })
})
