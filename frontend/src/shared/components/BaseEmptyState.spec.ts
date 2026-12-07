import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import BaseEmptyState from './BaseEmptyState.vue'

describe('BaseEmptyState', () => {
  it('제목과 안내 문구를 보여준다', () => {
    const w = mount(BaseEmptyState, {
      props: { title: '조건에 맞는 ETF가 없어요', description: '필터를 줄여보세요.' },
    })
    expect(w.text()).toContain('조건에 맞는 ETF가 없어요')
    expect(w.text()).toContain('필터를 줄여보세요.')
  })

  it('캐릭터 이미지는 장식이라 alt가 비어 있고 aria-hidden이다', () => {
    const w = mount(BaseEmptyState, { props: { title: '없음' } })
    const img = w.get('img')
    expect(img.attributes('alt')).toBe('')
    expect(img.attributes('aria-hidden')).toBe('true')
  })

  it('action 슬롯에 다음 행동 버튼을 넣을 수 있다', () => {
    const w = mount(BaseEmptyState, {
      props: { title: '없음' },
      slots: { action: '<button>필터 초기화</button>' },
    })
    expect(w.get('button').text()).toBe('필터 초기화')
  })

  it('안내 문구가 없으면 빈 문단을 그리지 않는다', () => {
    const w = mount(BaseEmptyState, { props: { title: '없음' } })
    expect(w.find('p').exists()).toBe(false)
  })
})
