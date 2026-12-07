import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'

import BaseCheckbox from './BaseCheckbox.vue'

describe('BaseCheckbox', () => {
  it('라벨을 눌러도 켜지는 진짜 체크박스다', () => {
    const w = mount(BaseCheckbox, {
      props: { modelValue: false },
      slots: { default: '이 ETF를 보유해 봤어요' },
    })
    const input = w.get('input')
    expect(input.attributes('type')).toBe('checkbox')
    expect(w.get('label').text()).toContain('이 ETF를 보유해 봤어요')
    expect(w.get('label').element.contains(input.element)).toBe(true)
  })

  it('누르면 update:modelValue를 보낸다 (v-model)', async () => {
    const w = mount(BaseCheckbox, { props: { modelValue: false }, slots: { default: '동의' } })
    await w.get('input').setValue(true)
    expect(w.emitted('update:modelValue')?.[0]).toEqual([true])
  })

  it('required면 "(필수)"를 붙이고 input에 required를 준다', () => {
    const w = mount(BaseCheckbox, {
      props: { modelValue: false, required: true },
      slots: { default: '이용약관 동의' },
    })
    expect(w.text()).toContain('(필수)')
    expect(w.get('input').attributes('required')).toBeDefined()
  })

  it('description을 aria-describedby로 잇는다', () => {
    const w = mount(BaseCheckbox, {
      props: { modelValue: false, description: '본인 응답이며 확인하지 않아요' },
      slots: { default: '보유해 봤어요' },
    })
    const id = w.get('input').attributes('aria-describedby')!
    expect(w.get(`#${CSS.escape(id)}`).text()).toBe('본인 응답이며 확인하지 않아요')
  })
})
