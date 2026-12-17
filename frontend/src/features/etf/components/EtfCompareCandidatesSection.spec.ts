import { describe, expect, it } from 'vitest'
import { mount, RouterLinkStub } from '@vue/test-utils'

import { compareCandidatesFixture as fixture } from '../compareCandidatesFixture'
import type { EtfCompareCandidates } from '../types'
import EtfCompareCandidatesSection from './EtfCompareCandidatesSection.vue'

// 로그인 상태(Pinia·인증 스토어) 없이 붙인다. 비회원도 같은 영역을 본다
function render(candidates: EtfCompareCandidates = fixture) {
  return mount(EtfCompareCandidatesSection, {
    props: { baseTicker: '000000', candidates },
    global: { stubs: { RouterLink: RouterLinkStub } },
  })
}

const rows = (wrapper: ReturnType<typeof render>, list: 'same-index' | 'holding-overlap') =>
  wrapper.findAll(`[data-list="${list}"] [data-candidate]`)

describe('EtfCompareCandidatesSection (CMP-03)', () => {
  it('제목과 두 소제목 아래 각 목록을 API 순서대로 보여준다', () => {
    const wrapper = render()
    expect(wrapper.text()).toContain('이 ETF와 비교해 볼 만한 ETF')
    expect(wrapper.get('[data-list="same-index"]').text()).toContain('같은 지수 ETF')
    expect(wrapper.get('[data-list="holding-overlap"]').text()).toContain('주요 종목 겹침 ETF')
    expect(rows(wrapper, 'same-index').map((r) => r.attributes('data-candidate'))).toEqual([
      '100001',
      '100002',
      '100003',
    ])
    expect(rows(wrapper, 'holding-overlap').map((r) => r.attributes('data-candidate'))).toEqual([
      '200001',
      '200002',
      '200003',
    ])
  })

  it('한 목록에 3개보다 많이 와도 앞의 3행만 보여준다', () => {
    const extra = { ...fixture.sameIndex[0]!, ticker: '100004', name: '테스트ETF 대표지수 G' }
    const wrapper = render({ ...fixture, sameIndex: [...fixture.sameIndex, extra] })
    expect(rows(wrapper, 'same-index')).toHaveLength(3)
    expect(wrapper.text()).not.toContain('테스트ETF 대표지수 G')
  })

  it('행마다 ETF 이름·종목코드와 이유 문구를 보여준다', () => {
    const wrapper = render()
    const same = rows(wrapper, 'same-index')
    expect(same[0]!.text()).toContain('테스트ETF 대표지수 A')
    expect(same[0]!.text()).toContain('100001')
    expect(same[0]!.text()).toContain('같은 테스트지수 200을 따라요 · 총보수 0.05%')
    expect(same[2]!.text()).toContain('같은 테스트지수 200을 따라요')
    expect(same[2]!.text()).not.toContain('총보수')
    const overlap = rows(wrapper, 'holding-overlap')
    expect(overlap[0]!.text()).toContain('상위 10개 중 8개가 같아요 · 테스트종목A, 테스트종목B 외')
  })

  it('행 이름은 그 ETF 상세로 간다', () => {
    const link = rows(render(), 'same-index')[0]!.get('[data-testid="candidate-name"]')
    expect(link.findComponent(RouterLinkStub).props('to')).toBe('/etf/100001')
  })

  it('[비교하기]는 같은 탭에서 기준 ETF를 첫 번째로 둔 비교 화면으로 가고 기록을 남긴다', () => {
    const button = rows(render(), 'holding-overlap')[1]!.findAllComponents(RouterLinkStub).at(-1)!
    expect(button.text()).toBe('비교하기')
    expect(button.props('to')).toBe('/compare?codes=000000,200002')
    // replace가 아니라 push여야 뒤로가기로 상세에 돌아온다. 새 탭으로 열지 않는다
    expect(button.props('replace')).toBeFalsy()
    expect(button.attributes('target')).toBeUndefined()
    // 행마다 같은 글자라 화면 읽기 프로그램이 어느 ETF와 비교하는지 구분하게 이름을 붙인다
    expect(button.attributes('aria-label')).toBe('테스트ETF 성장주 E 비교하기')
  })

  it('같은 지수 목록이 비면 그 소제목도 없고 겹침 목록만 보인다', () => {
    const wrapper = render({ ...fixture, sameIndex: [] })
    expect(wrapper.find('[data-list="same-index"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('같은 지수 ETF')
    expect(rows(wrapper, 'holding-overlap')).toHaveLength(3)
  })

  it('겹침 목록이 비면 그 소제목도 없고 같은 지수 목록만 보인다', () => {
    const wrapper = render({ ...fixture, holdingOverlap: [] })
    expect(wrapper.find('[data-list="holding-overlap"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('주요 종목 겹침 ETF')
    expect(rows(wrapper, 'same-index')).toHaveLength(3)
  })

  it('두 목록이 모두 비면 영역 전체가 없다', () => {
    const wrapper = render({ sameIndex: [], holdingOverlap: [] })
    expect(wrapper.find('[data-area="compare-candidates"]').exists()).toBe(false)
    expect(wrapper.text()).toBe('')
  })

  it('비교에 담기 버튼을 두지 않는다', () => {
    expect(render().text()).not.toContain('비교에 담기')
  })
})
