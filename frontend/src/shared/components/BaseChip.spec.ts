import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import BaseChip from './BaseChip.vue'

describe('BaseChip', () => {
  it('isSelected를 넘기지 않으면 누를 수 없는 정보 태그(span)다', () => {
    const w = mount(BaseChip, { slots: { default: '주식형' } })
    expect(w.element.tagName).toBe('SPAN')
    expect(w.classes()).toEqual(
      expect.arrayContaining(['rounded-full', 'border-line', 'bg-surface']),
    )
  })

  it('isSelected를 넘기면 aria-pressed가 있는 버튼이 된다', () => {
    const w = mount(BaseChip, { props: { isSelected: false } })
    expect(w.element.tagName).toBe('BUTTON')
    expect(w.attributes('type')).toBe('button')
    expect(w.attributes('aria-pressed')).toBe('false')
  })

  it('하나만 고르는 칩(single)은 선택 시 잉크 바탕이다', () => {
    const w = mount(BaseChip, { props: { isSelected: true } })
    expect(w.attributes('aria-pressed')).toBe('true')
    expect(w.classes()).toEqual(expect.arrayContaining(['bg-ink', 'text-white']))
  })

  it('여러 개 켜는 칩(multi)은 선택 시 브랜드 옅은 바탕이다', () => {
    const w = mount(BaseChip, { props: { isSelected: true, mode: 'multi' } })
    expect(w.classes()).toEqual(
      expect.arrayContaining(['bg-brand-soft', 'border-brand-line', 'text-brand']),
    )
  })

  it('누르면 toggle 이벤트를 보낸다', async () => {
    const w = mount(BaseChip, { props: { isSelected: false } })
    await w.trigger('click')
    expect(w.emitted('toggle')).toHaveLength(1)
  })
})
