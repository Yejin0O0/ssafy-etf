import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'

import type { EtfDetailDistributions } from '../types'
import EtfDistributionsSection from './EtfDistributionsSection.vue'

const distributions: EtfDetailDistributions = {
  frequency: 'MONTHLY',
  rate: 0.0345,
  payments: [
    { recordDate: '2026-11-27', payDate: '2026-12-01', amountPerShare: 1200 },
    { recordDate: '2026-10-30', payDate: '2026-11-03', amountPerShare: 12.5 },
    { recordDate: '2026-09-30', payDate: null, amountPerShare: 1100 },
  ],
  baseDate: '2026-12-10',
  source: 'ETFRO',
  delayed: false,
}

function mountWith(overrides: Partial<EtfDetailDistributions> = {}) {
  return mount(EtfDistributionsSection, {
    props: { distributions: { ...distributions, ...overrides } },
  })
}

function rows(wrapper: ReturnType<typeof mountWith>) {
  return wrapper.findAll('tbody tr').map((tr) => tr.findAll('td').map((td) => td.text()))
}

describe('EtfDistributionsSection', () => {
  it('지급 내역을 받은 순서(최신순) 그대로 지급기준일·실지급일·주당 분배금 표로 보여준다 (MVP-D06)', () => {
    const wrapper = mountWith()
    expect(wrapper.findAll('thead th').map((th) => th.text())).toEqual([
      '지급기준일',
      '실지급일',
      '주당 분배금',
    ])
    expect(rows(wrapper).map((row) => row[0])).toEqual(['2026.11.27', '2026.10.30', '2026.09.30'])
    expect(rows(wrapper)[0]).toEqual(['2026.11.27', '2026.12.01', '1,200원'])
  })

  it('금액은 N원이고 소수가 있으면 12.5원처럼 소수를 살린다', () => {
    const amounts = rows(mountWith()).map((row) => row[2])
    expect(amounts).toEqual(['1,200원', '12.5원', '1,100원'])
  })

  it('실지급일이 없으면 그 칸만 -다', () => {
    const row = mountWith().findAll('tbody tr')[2]!.findAll('td')
    expect(row[0]!.text()).toBe('2026.09.30')
    expect(row[1]!.text()).toContain('데이터 미확인')
    expect(row[2]!.text()).toBe('1,100원')
  })

  it('실지급일과 주당 분배금이 없으면 해당 두 칸에 데이터 미확인을 표시한다', () => {
    const wrapper = mountWith({
      payments: [{ recordDate: '2026-09-30', payDate: null, amountPerShare: null }],
    })
    const cells = wrapper.findAll('tbody td')

    expect(cells[0]!.text()).toBe('2026.09.30')
    for (const cell of cells.slice(1)) {
      expect(cell.text()).toContain('-')
      expect(cell.text()).toContain('데이터 미확인')
    }
  })

  it('지급 내역이 비면 표 대신 -와 데이터 미확인을 보여준다', () => {
    const wrapper = mountWith({ payments: [] })
    expect(wrapper.find('table').exists()).toBe(false)
    const empty = wrapper.find('[data-testid="payments-empty"]')
    expect(empty.text()).toContain('-')
    expect(empty.text()).toContain('데이터 미확인')
  })

  it('지급 내역이 비고 주기가 NONE이면 데이터 미확인 대신 분배 없음을 보여준다', () => {
    const wrapper = mountWith({ payments: [], frequency: 'NONE' })
    const empty = wrapper.find('[data-testid="payments-empty"]')
    expect(empty.text()).toContain('분배 없음')
    expect(empty.text()).not.toContain('데이터 미확인')
  })

  it('주기가 월·분기·반기·연이면 그 이름을, NONE이면 분배 없음을, null이면 정보 미확인을 보여준다', () => {
    const cases = [
      ['MONTHLY', '월'],
      ['QUARTERLY', '분기'],
      ['SEMI_ANNUAL', '반기'],
      ['ANNUAL', '연'],
      ['NONE', '분배 없음'],
      [null, '정보 미확인'],
    ] as const
    for (const [frequency, text] of cases) {
      expect(mountWith({ frequency }).find('[data-cell="frequency"] dd').text()).toBe(text)
    }
  })

  it('주기가 UNDETERMINED(판단 불가)면 주기 칸이 없다', () => {
    const wrapper = mountWith({ frequency: 'UNDETERMINED' })
    expect(wrapper.find('[data-cell="frequency"]').exists()).toBe(false)
    expect(wrapper.find('table').exists()).toBe(true)
  })

  it('최근 12개월 분배율은 퍼센트로 보여주고 0은 0.00%다 (MVP-D06)', () => {
    const cell = mountWith().find('[data-cell="yield"]')
    expect(cell.find('dt').text()).toBe('최근 12개월 분배율')
    expect(cell.find('dd').text()).toBe('3.45%')
    expect(mountWith({ rate: 0 }).find('[data-cell="yield"] dd').text()).toBe('0.00%')
  })

  it('최근 12개월 분배율이 없으면 -와 데이터 미확인 툴팁이다', () => {
    const dd = mountWith({ rate: null }).find('[data-cell="yield"] dd')
    expect(dd.text()).toContain('-')
    expect(dd.text()).toContain('데이터 미확인')
  })

  it('이전 API 응답에 분배율 필드가 없어도 NaN이 아니라 -와 데이터 미확인 툴팁이다', () => {
    const { rate: _rate, ...legacy } = distributions
    const wrapper = mount(EtfDistributionsSection, {
      props: { distributions: legacy as EtfDetailDistributions },
    })
    const dd = wrapper.find('[data-cell="yield"] dd')
    expect(dd.text()).not.toContain('NaN')
    expect(dd.text()).toContain('데이터 미확인')
  })

  it('주기가 판단 불가라서 주기 칸이 없어도 최근 12개월 분배율 칸은 보인다', () => {
    const wrapper = mountWith({ frequency: 'UNDETERMINED' })
    expect(wrapper.find('[data-cell="frequency"]').exists()).toBe(false)
    expect(wrapper.find('[data-cell="yield"] dd').text()).toBe('3.45%')
  })

  it('제목 옆에 ETFro 기준일이 보이고, 지연이면 지연 배지가 붙는다', () => {
    const onTime = mountWith()
    expect(onTime.find('h2').text()).toBe('분배금')
    expect(onTime.find('[data-testid="distributions-date"]').text()).toContain('2026.12.10')
    expect(onTime.find('[data-testid="distributions-delayed"]').exists()).toBe(false)

    const delayed = mountWith({ delayed: true })
    expect(delayed.find('[data-testid="distributions-delayed"]').text()).toBe('지연')
  })

  it('ETFro 기준일이 없으면 기준일 문구를 붙이지 않는다', () => {
    const wrapper = mountWith({ baseDate: null })
    expect(wrapper.find('[data-testid="distributions-date"]').exists()).toBe(false)
  })
})
