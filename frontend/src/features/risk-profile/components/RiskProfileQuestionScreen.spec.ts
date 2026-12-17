import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'

import RiskProfileQuestionScreen from './RiskProfileQuestionScreen.vue'

// 문항 진행 화면은 전역 헤더 대신 서비스 이름과 나가는 링크만 있는 자체 헤더를 쓴다 (MVP-H03 예외, CMP-01)
describe('RiskProfileQuestionScreen 자체 헤더', () => {
  it('전역 헤더 메뉴(ETF 비교 포함)를 두지 않는다', async () => {
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: '/:pathMatch(.*)*', component: { template: '<div />' } }],
    })
    await router.push('/test')
    const w = mount(RiskProfileQuestionScreen, {
      slots: { default: '<p>문항</p>' },
      global: { plugins: [router] },
    })
    expect(w.find('nav[aria-label="주 메뉴"]').exists()).toBe(false)
    expect(w.get('header').text()).not.toContain('ETF 비교')
    expect(w.findAll('header a').map((a) => a.attributes('href'))).toEqual(['/', '/'])
  })
})
