import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import BaseHeartButton from './BaseHeartButton.vue'

// 용어집 '찜': ETF를 관심 ETF에 넣거나 빼는 동작. 화면에서는 하트.
describe('BaseHeartButton (찜)', () => {
  it('찜 상태를 aria-pressed로 알리고 이름은 "관심 ETF 찜"이다', () => {
    const off = mount(BaseHeartButton, { props: { isPressed: false } }).get('button')
    expect(off.attributes('aria-pressed')).toBe('false')
    expect(off.attributes('aria-label')).toBe('관심 ETF 찜')
    expect(
      mount(BaseHeartButton, { props: { isPressed: true } })
        .get('button')
        .attributes('aria-pressed'),
    ).toBe('true')
  })

  it('목록처럼 하트가 여럿이면 label로 종목을 구분하는 이름을 준다', () => {
    const button = mount(BaseHeartButton, {
      props: { isPressed: true, label: '테스트ETF 관심 ETF 찜' },
    }).get('button')
    expect(button.attributes('aria-label')).toBe('테스트ETF 관심 ETF 찜')
  })

  it('찜하면 하트를 like 색으로 채운다', () => {
    const on = mount(BaseHeartButton, { props: { isPressed: true } })
    expect(on.get('path').classes()).toEqual(expect.arrayContaining(['fill-like', 'stroke-like']))
    const off = mount(BaseHeartButton, { props: { isPressed: false } })
    expect(off.get('path').classes()).toContain('fill-none')
  })

  it('누르면 바뀔 상태를 toggle로 보낸다 (즉시 반영·실패 시 되돌리기는 도메인이 맡는다)', async () => {
    const w = mount(BaseHeartButton, { props: { isPressed: false } })
    await w.get('button').trigger('click')
    expect(w.emitted('toggle')?.[0]).toEqual([true])
  })

  it('disabled면 누를 수 없다', async () => {
    const w = mount(BaseHeartButton, { props: { isPressed: false, disabled: true } })
    await w.get('button').trigger('click')
    expect(w.emitted('toggle')).toBeUndefined()
  })
})
