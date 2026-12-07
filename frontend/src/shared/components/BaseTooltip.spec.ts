import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import BaseTooltip from './BaseTooltip.vue'

describe('BaseTooltip', () => {
  it('대상과 설명을 aria-describedby로 잇는다', () => {
    const w = mount(BaseTooltip, {
      props: { text: '분배금 재투자 기준' },
      slots: { default: '1년 수익' },
    })
    const trigger = w.get('[tabindex="0"]')
    const tip = w.get('[role="tooltip"]')
    expect(trigger.text()).toBe('1년 수익')
    expect(tip.text()).toBe('분배금 재투자 기준')
    expect(trigger.attributes('aria-describedby')).toBe(tip.attributes('id'))
  })

  it('한 화면에 여러 개를 그려도 id가 겹치지 않는다', () => {
    const w = mount({
      components: { BaseTooltip },
      template:
        '<div><BaseTooltip text="a">1</BaseTooltip><BaseTooltip text="b">2</BaseTooltip></div>',
    })
    const [a, b] = w.findAll('[role="tooltip"]').map((t) => t.attributes('id'))
    expect(a).toBeTruthy()
    expect(a).not.toBe(b)
  })

  // WCAG 1.4.13: 포인터나 포커스를 옮기지 않고도 닫을 수 있어야 한다
  it('Esc를 누르면 닫고, 다시 마우스를 올리거나 포커스하면 연다', async () => {
    const w = mount(BaseTooltip, {
      props: { text: '분배금 재투자 기준' },
      slots: { default: '1년 수익' },
    })
    const shown = () => w.get('[role="tooltip"]').classes().includes('group-hover:opacity-100')
    expect(shown()).toBe(true)
    await w.get('[tabindex="0"]').trigger('keydown', { key: 'Escape' })
    expect(shown()).toBe(false)
    await w.trigger('mouseenter')
    expect(shown()).toBe(true)
  })

  it('긴 설명은 한 줄로 넘치지 않고 줄을 바꾼다', () => {
    const w = mount(BaseTooltip, { props: { text: '긴 설명' }, slots: { default: '대상' } })
    const c = w.get('[role="tooltip"]').classes()
    expect(c).not.toContain('whitespace-nowrap')
    expect(c).toContain('max-w-60')
  })
})
