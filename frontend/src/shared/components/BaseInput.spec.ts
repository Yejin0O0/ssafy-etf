import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import BaseInput from './BaseInput.vue'

describe('BaseInput', () => {
  it('라벨과 입력칸을 for/id로 잇는다', () => {
    const w = mount(BaseInput, { props: { label: '이메일', modelValue: '' } })
    const input = w.get('input')
    expect(w.get('label').attributes('for')).toBe(input.attributes('id'))
    expect(w.get('label').text()).toBe('이메일')
  })

  it('입력하면 update:modelValue를 보낸다 (v-model)', async () => {
    const w = mount(BaseInput, { props: { label: '이메일', modelValue: '' } })
    await w.get('input').setValue('test@example.com')
    expect(w.emitted('update:modelValue')?.[0]).toEqual(['test@example.com'])
  })

  it('오류가 있으면 입력칸 아래에 문구를 보이고 aria-invalid·aria-describedby를 단다', () => {
    const w = mount(BaseInput, {
      props: { label: '이메일', modelValue: 'a@', error: '이메일 형식을 확인해주세요' },
    })
    const input = w.get('input')
    const msg = w.get('[data-error]')
    expect(msg.text()).toBe('이메일 형식을 확인해주세요')
    expect(input.attributes('aria-invalid')).toBe('true')
    expect(input.attributes('aria-describedby')).toBe(msg.attributes('id'))
  })

  it('오류가 없으면 aria-invalid를 달지 않는다', () => {
    const w = mount(BaseInput, { props: { label: '이메일', modelValue: '' } })
    expect(w.get('input').attributes('aria-invalid')).toBeUndefined()
  })

  it('type·placeholder 같은 나머지 속성은 input에 그대로 넘긴다', () => {
    const w = mount(BaseInput, {
      props: { label: '비밀번호', modelValue: '' },
      attrs: { type: 'password', placeholder: '8자 이상', autocomplete: 'current-password' },
    })
    const input = w.get('input')
    expect(input.attributes('type')).toBe('password')
    expect(input.attributes('placeholder')).toBe('8자 이상')
    expect(input.attributes('autocomplete')).toBe('current-password')
  })
})
