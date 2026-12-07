import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import BaseErrorState from './BaseErrorState.vue'

describe('BaseErrorState', () => {
  it('기본 제목과 다시 시도 버튼을 보여준다', () => {
    const w = mount(BaseErrorState)
    expect(w.text()).toContain('불러오지 못했어요')
    expect(w.get('button').text()).toBe('다시 시도')
  })

  it('다시 시도를 누르면 retry 이벤트를 보낸다', async () => {
    const w = mount(BaseErrorState)
    await w.get('button').trigger('click')
    expect(w.emitted('retry')).toHaveLength(1)
  })

  it('message를 넘기면 안내 문구로 보여준다', () => {
    const w = mount(BaseErrorState, { props: { message: '인터넷 연결을 확인해주세요.' } })
    expect(w.text()).toContain('인터넷 연결을 확인해주세요.')
  })

  it('role="alert"로 화면 읽기 프로그램에 알린다', () => {
    const w = mount(BaseErrorState)
    expect(w.attributes('role')).toBe('alert')
  })

  it('빈 상태와 같이 장식용 캐릭터를 보여준다', () => {
    const img = mount(BaseErrorState).get('img')
    expect(img.attributes('alt')).toBe('')
    expect(img.attributes('aria-hidden')).toBe('true')
  })
})
