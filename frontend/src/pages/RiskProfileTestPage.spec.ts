import { describe, expect, it } from 'vitest'
import { mount, RouterLinkStub } from '@vue/test-utils'
import { createPinia } from 'pinia'
import RiskProfileTestPage from './RiskProfileTestPage.vue'

describe('RiskProfileTestPage (준비 중)', () => {
  it('준비 중 안내와 홈으로 돌아가는 링크를 보여준다', () => {
    const w = mount(RiskProfileTestPage, {
      global: { plugins: [createPinia()], stubs: { RouterLink: RouterLinkStub } },
    })
    expect(w.text()).toContain('투자 스타일 테스트를 준비 중이에요')
    expect(w.text()).not.toContain('페이지를 찾을 수 없어요')
    expect(w.findAllComponents(RouterLinkStub).some((l) => l.props('to') === '/')).toBe(true)
  })

  it('준비 중 카드를 헤더 아래 남은 높이의 세로 가운데에 둔다', () => {
    const w = mount(RiskProfileTestPage, {
      global: { plugins: [createPinia()], stubs: { RouterLink: RouterLinkStub } },
    })
    expect(w.get('main').classes()).toContain('flex-1')
    expect(w.get('[data-testid="test-pending"]').classes()).toContain('my-auto')
  })
})
