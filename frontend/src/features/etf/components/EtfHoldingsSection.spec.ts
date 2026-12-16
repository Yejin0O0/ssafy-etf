import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'

import type { EtfDetailHolding, EtfDetailHoldings } from '../types'
import EtfHoldingsSection from './EtfHoldingsSection.vue'

/** 순위 1부터 count개. 종목 이름은 테스트종목N번, 비중은 1% */
function holdingRows(
  count: number,
  override: (rank: number) => Partial<EtfDetailHolding> = () => ({}),
) {
  return Array.from({ length: count }, (_, i): EtfDetailHolding => {
    const rank = i + 1
    return {
      rank,
      name: `테스트종목${rank}번`,
      weight: 0.01,
      cashOrDerivative: false,
      ...override(rank),
    }
  })
}

function render(overrides: Partial<EtfDetailHoldings> = {}) {
  return mount(EtfHoldingsSection, {
    props: {
      holdings: {
        items: holdingRows(12),
        baseDate: '2026-12-04',
        source: 'ETFRO',
        delayed: false,
        partiallyDisclosed: false,
        ...overrides,
      },
    },
  })
}

const rows = (wrapper: ReturnType<typeof render>) => wrapper.findAll('[data-holding]')

describe('EtfHoldingsSection (MVP-D03)', () => {
  it('12개면 처음 10행만 순위대로 보여주고 라벨은 공개된 구성종목 12개다', () => {
    const wrapper = render()
    expect(rows(wrapper)).toHaveLength(10)
    expect(rows(wrapper)[0]!.text()).toContain('테스트종목1번')
    expect(rows(wrapper)[9]!.text()).toContain('테스트종목10번')
    expect(wrapper.text()).not.toContain('테스트종목11번')
    expect(wrapper.text()).toContain('공개된 구성종목 12개')
  })

  it('[전체 보기]를 누르면 받은 12행을 모두 보여주고 라벨은 그대로다', async () => {
    const wrapper = render()
    await wrapper.get('[data-testid="holdings-expand"]').trigger('click')
    expect(rows(wrapper)).toHaveLength(12)
    expect(rows(wrapper)[11]!.text()).toContain('테스트종목12번')
    expect(wrapper.text()).toContain('공개된 구성종목 12개')
  })

  it('현금·파생 행도 빼지 않고 순위대로 10행으로 자른다', () => {
    const wrapper = render({ items: holdingRows(12, (rank) => ({ cashOrDerivative: rank === 3 })) })
    expect(rows(wrapper)).toHaveLength(10)
    expect(rows(wrapper)[2]!.attributes('data-kind')).toBe('cash')
  })

  it('10개 이하면 [전체 보기]가 없다', () => {
    for (const count of [10, 3]) {
      const wrapper = render({ items: holdingRows(count) })
      expect(rows(wrapper)).toHaveLength(count)
      expect(wrapper.find('[data-testid="holdings-expand"]').exists()).toBe(false)
      expect(wrapper.text()).toContain(`공개된 구성종목 ${count}개`)
    }
  })

  it('현금·파생 행은 현금·파생 표시를 붙이고 종목 행과 다르게 구분한다', () => {
    const wrapper = render({
      items: holdingRows(3, (rank) => ({
        cashOrDerivative: rank === 2,
        name: rank === 2 ? '테스트현금' : `테스트종목${rank}번`,
      })),
    })
    const [stock, cash] = rows(wrapper)
    expect(stock!.attributes('data-kind')).toBe('stock')
    expect(stock!.text()).not.toContain('현금·파생')
    expect(cash!.attributes('data-kind')).toBe('cash')
    expect(cash!.text()).toContain('현금·파생')
    expect(cash!.text()).toContain('테스트현금')
    expect(cash!.classes()).not.toEqual(stock!.classes())
  })

  it('비중은 퍼센트로 보여주고, 없으면 미공개, 0은 0.00%로 구분한다', () => {
    const wrapper = render({
      items: holdingRows(3, (rank) => ({ weight: [0.125, null, 0][rank - 1] })),
    })
    const [first, second, third] = rows(wrapper)
    expect(first!.text()).toContain('12.50%')
    expect(second!.text()).toContain('미공개')
    expect(third!.text()).toContain('0.00%')
    expect(third!.text()).not.toContain('미공개')
  })

  it('이름이 없는 행은 -와 데이터 미확인 툴팁을 보여준다', () => {
    const wrapper = render({
      items: holdingRows(2, (rank) => ({ name: rank === 1 ? null : '테스트종목2번' })),
    })
    expect(rows(wrapper)[0]!.text()).toContain('-')
    expect(rows(wrapper)[0]!.text()).toContain('데이터 미확인')
  })

  it('구성종목이 없으면 -와 데이터 미확인 툴팁만 보이고 표와 [전체 보기]·라벨은 없다', () => {
    const wrapper = render({ items: [], baseDate: null })
    expect(wrapper.find('table').exists()).toBe(false)
    expect(rows(wrapper)).toHaveLength(0)
    expect(wrapper.find('[data-testid="holdings-expand"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="holdings-missing"]').text()).toContain('-')
    expect(wrapper.find('[data-testid="holdings-missing"]').text()).toContain('데이터 미확인')
    expect(wrapper.text()).not.toContain('공개된 구성종목')
  })

  it('제목 옆에 YYYY.MM.DD 기준 구성 기준일을 보여주고, 날짜가 없으면 붙이지 않는다', () => {
    expect(render().get('[data-testid="holdings-base-date"]').text()).toBe('2026.12.04 기준')
    expect(render({ baseDate: null }).find('[data-testid="holdings-base-date"]').exists()).toBe(
      false,
    )
  })

  it('지연이면 지연 배지를 붙이고, 아니면 붙이지 않는다', () => {
    expect(render({ delayed: true }).find('[data-testid="holdings-delayed"]').text()).toBe('지연')
    expect(render().find('[data-testid="holdings-delayed"]').exists()).toBe(false)
  })

  it('행 안에 링크와 버튼이 없고 행을 눌러도 아무 일도 일어나지 않는다', async () => {
    const wrapper = render()
    for (const row of rows(wrapper)) {
      expect(row.find('a, button, [role="button"], [role="link"]').exists()).toBe(false)
    }
    const before = wrapper.html()
    await rows(wrapper)[0]!.trigger('click')
    expect(wrapper.html()).toBe(before)
  })

  it('일부 공개면 공개된 구성종목 N개와 함께 운용사가 일부만 공개했어요가 보인다', () => {
    const notice = render({ partiallyDisclosed: true }).get('[data-testid="holdings-partial"]')
    expect(notice.text()).toBe('운용사가 일부만 공개했어요')
    expect(render({ partiallyDisclosed: true }).text()).toContain('공개된 구성종목 12개')
  })

  it('일부 공개가 아니면 안내 없이 공개된 구성종목 N개만 보인다', () => {
    const wrapper = render({ partiallyDisclosed: false })
    expect(wrapper.find('[data-testid="holdings-partial"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('일부만 공개')
    expect(wrapper.text()).toContain('공개된 구성종목 12개')
  })

  it('구성종목을 받지 못했으면 일부 공개여도 안내 없이 미확인만 보인다', () => {
    const wrapper = render({ items: [], partiallyDisclosed: true })
    expect(wrapper.find('[data-testid="holdings-partial"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="holdings-missing"]').text()).toContain('데이터 미확인')
  })

  it('화면 어디에도 전체 종목이라는 말이 없다', async () => {
    expect(render({ partiallyDisclosed: true }).text()).not.toContain('전체 종목')
    const wrapper = render()
    expect(wrapper.text()).not.toContain('전체 종목')
    await wrapper.get('[data-testid="holdings-expand"]').trigger('click')
    expect(wrapper.text()).not.toContain('전체 종목')
    expect(render({ items: [] }).text()).not.toContain('전체 종목')
  })
})
