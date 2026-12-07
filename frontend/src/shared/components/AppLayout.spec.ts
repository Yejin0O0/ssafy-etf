import { describe, expect, it } from 'vitest'
import { mount, RouterLinkStub } from '@vue/test-utils'

import AppLayout from './AppLayout.vue'

const nav = [{ to: '/etfs', label: 'ETF 둘러보기' }]
const opts = (props = {}, slots = {}) => ({
  props: { nav, ...props },
  slots: { default: '<p>본문</p>', ...slots },
  global: { stubs: { RouterLink: RouterLinkStub } },
})

describe('AppLayout (페이지 틀)', () => {
  it('헤더와 main을 그리고 본문은 main 안에 둔다', () => {
    const w = mount(AppLayout, opts())
    expect(w.find('header').exists()).toBe(true)
    expect(w.get('main').text()).toContain('본문')
  })

  it('맨 앞에 "본문으로 건너뛰기" 링크를 두고 main으로 이어준다', () => {
    const w = mount(AppLayout, opts())
    const skip = w.get('a')
    expect(skip.text()).toBe('본문으로 건너뛰기')
    expect(skip.attributes('href')).toBe('#main')
    expect(w.get('main').attributes('id')).toBe('main')
  })

  it('tone="page"면 정보 화면 바탕(bg-page), 기본은 흰 바탕이다', () => {
    expect(mount(AppLayout, opts()).classes()).toContain('bg-surface')
    expect(mount(AppLayout, opts({ tone: 'page' })).classes()).toContain('bg-page')
  })

  it('search·account 슬롯을 헤더로 넘긴다', () => {
    const w = mount(AppLayout, opts({}, { account: '<button>로그인</button>' }))
    expect(w.get('header').text()).toContain('로그인')
  })
})
