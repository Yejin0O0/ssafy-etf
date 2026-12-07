import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import BaseChangeRate from './BaseChangeRate.vue'

describe('BaseChangeRate (등락률)', () => {
  it('상승은 빨강(text-up)과 ▲, + 부호로 표시한다', () => {
    const w = mount(BaseChangeRate, { props: { rate: 0.0123 } })
    expect(w.text()).toContain('+1.23%')
    expect(w.text()).toContain('▲')
    expect(w.classes()).toContain('text-up')
  })

  it('하락은 파랑(text-down)과 ▼, − 부호로 표시한다', () => {
    const w = mount(BaseChangeRate, { props: { rate: -0.0045 } })
    expect(w.text()).toContain('−0.45%')
    expect(w.text()).toContain('▼')
    expect(w.classes()).toContain('text-down')
  })

  it('0이면 화살표 없이 기본 글자색으로 표시한다', () => {
    const w = mount(BaseChangeRate, { props: { rate: 0 } })
    expect(w.text()).toBe('0.00%')
    expect(w.classes()).toContain('text-ink')
  })

  it('화면 읽기 프로그램에는 상승·하락을 글자로 알린다', () => {
    expect(
      mount(BaseChangeRate, { props: { rate: 0.01 } })
        .get('.sr-only')
        .text(),
    ).toBe('상승')
    expect(
      mount(BaseChangeRate, { props: { rate: -0.01 } })
        .get('.sr-only')
        .text(),
    ).toBe('하락')
  })

  it('값이 없으면 색 없이 -와 "데이터 미확인" 툴팁을 보여준다 (결측 사유: 미확인)', () => {
    const w = mount(BaseChangeRate, { props: { rate: null } })
    expect(w.get('[tabindex="0"]').text()).toBe('-')
    expect(w.get('[role="tooltip"]').text()).toBe('데이터 미확인')
    expect(w.classes()).toContain('text-ink-mute')
  })

  it('기준일을 넘기면 옆에 함께 표시한다', () => {
    const w = mount(BaseChangeRate, { props: { rate: 0.01, baseDate: '2026-12-04' } })
    expect(w.text()).toContain('2026.12.04 기준')
  })
})
