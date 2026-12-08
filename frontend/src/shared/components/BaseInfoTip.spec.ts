import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'

import BaseInfoTip from './BaseInfoTip.vue'

// MVP-D02 "어려운 용어는 툴팁", D04 "항목마다 툴팁", D05·L06 위험 수준 "ⓘ 툴팁"
describe('BaseInfoTip (ⓘ 설명)', () => {
  it('ⓘ 버튼에 무엇에 대한 설명인지 이름을 붙인다', () => {
    const w = mount(BaseInfoTip, {
      props: { label: '총보수', text: '1년 동안 운용사에 내는 비용이에요.' },
    })
    expect(w.get('button').attributes('aria-label')).toBe('총보수 설명')
    expect(w.get('button').text()).toBe('i')
  })

  it('설명을 tooltip으로 잇는다 (aria-describedby)', () => {
    const w = mount(BaseInfoTip, {
      props: { label: '총보수', text: '1년 동안 운용사에 내는 비용이에요.' },
    })
    const tip = w.get('[role="tooltip"]')
    expect(tip.text()).toBe('1년 동안 운용사에 내는 비용이에요.')
    expect(w.get('button').attributes('aria-describedby')).toBe(tip.attributes('id'))
  })

  it('누르면 고정해서 열고(모바일), 다시 누르거나 Esc면 닫는다', async () => {
    const w = mount(BaseInfoTip, { props: { label: '총보수', text: '설명' } })
    const btn = w.get('button')
    expect(btn.attributes('aria-expanded')).toBe('false')
    await btn.trigger('click')
    expect(btn.attributes('aria-expanded')).toBe('true')
    expect(w.get('[role="tooltip"]').classes()).toContain('opacity-100')
    await btn.trigger('keydown', { key: 'Escape' })
    expect(btn.attributes('aria-expanded')).toBe('false')
  })

  it('align이 end면 설명을 버튼 오른쪽 끝에 맞춰 화면 밖으로 나가지 않게 한다', () => {
    const w = mount(BaseInfoTip, { props: { label: '위험 수준', text: '설명', align: 'end' } })
    expect(w.get('[role="tooltip"]').classes()).toContain('right-0')
    expect(w.get('[role="tooltip"]').classes()).not.toContain('left-1/2')
  })
})
