import { describe, expect, it } from 'vitest'
import { mount, RouterLinkStub } from '@vue/test-utils'
import BaseButton from './BaseButton.vue'

describe('BaseButton', () => {
  it('기본값은 주 버튼(잉크 바탕, 흰 글자), 보통 크기, type="button"이다', () => {
    const w = mount(BaseButton, { slots: { default: '시작하기' } })
    const b = w.get('button')
    expect(b.text()).toBe('시작하기')
    expect(b.attributes('type')).toBe('button')
    expect(b.classes()).toEqual(expect.arrayContaining(['bg-ink', 'text-white', 'h-11', 'text-15']))
  })

  it('주 버튼은 브랜드 블루를 바탕으로 쓰지 않는다', () => {
    for (const variant of ['primary', 'secondary', 'text', 'danger'] as const) {
      const w = mount(BaseButton, { props: { variant } })
      expect(w.get('button').classes()).not.toContain('bg-brand')
    }
  })

  it('보조 버튼은 흰 바탕에 line 테두리를 쓴다', () => {
    const w = mount(BaseButton, { props: { variant: 'secondary' } })
    expect(w.get('button').classes()).toEqual(
      expect.arrayContaining(['bg-surface', 'border-line', 'text-ink']),
    )
  })

  it('텍스트 버튼은 바탕 없이 ink-label 글자를 쓴다', () => {
    const w = mount(BaseButton, { props: { variant: 'text' } })
    expect(w.get('button').classes()).toContain('text-ink-label')
    expect(w.get('button').classes()).not.toContain('bg-ink')
  })

  it('위험 버튼은 caution 바탕을 쓴다', () => {
    const w = mount(BaseButton, { props: { variant: 'danger' } })
    expect(w.get('button').classes()).toEqual(expect.arrayContaining(['bg-caution', 'text-white']))
  })

  it('크기 lg는 h-12 text-16, sm은 h-9 text-14다', () => {
    expect(
      mount(BaseButton, { props: { size: 'lg' } })
        .get('button')
        .classes(),
    ).toEqual(expect.arrayContaining(['h-12', 'text-16']))
    expect(
      mount(BaseButton, { props: { size: 'sm' } })
        .get('button')
        .classes(),
    ).toEqual(expect.arrayContaining(['h-9', 'text-14']))
  })

  it('disabled면 버튼이 비활성되고 click 이벤트가 나가지 않는다', async () => {
    const w = mount(BaseButton, { props: { disabled: true } })
    expect(w.get('button').attributes('disabled')).toBeDefined()
    await w.get('button').trigger('click')
    expect(w.emitted('click')).toBeUndefined()
  })

  it('type="submit"을 넘기면 그대로 쓴다', () => {
    const w = mount(BaseButton, { props: { type: 'submit' } })
    expect(w.get('button').attributes('type')).toBe('submit')
  })

  it('to가 있으면 같은 모양의 내부 이동 링크로 그린다', () => {
    const w = mount(BaseButton, {
      props: { to: '/etfs', size: 'lg' },
      slots: { default: 'ETF 탐색하기' },
      global: { stubs: { RouterLink: RouterLinkStub } },
    })
    expect(w.find('button').exists()).toBe(false)
    const link = w.getComponent(RouterLinkStub)
    expect(link.props('to')).toBe('/etfs')
    expect(link.classes()).toEqual(expect.arrayContaining(['bg-ink', 'text-white', 'h-12']))
    expect(link.attributes('type')).toBeUndefined()
  })
})
