import { afterEach, describe, expect, it } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'

import AppLayout from './AppLayout.vue'
import { appHeaderParts } from './appHeaderParts'

let w: VueWrapper | undefined
afterEach(() => {
  w?.unmount()
  w = undefined
})

const parts = appHeaderParts({
  search: { template: '<input type="search" aria-label="검색" />' },
  account: { template: '<a href="/login">로그인</a>' },
})

async function render({ props = {}, withParts = true } = {}) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/:pathMatch(.*)*', component: { template: '<div />' } }],
  })
  await router.push('/community')
  w = mount(AppLayout, {
    props,
    slots: { default: '<p>본문</p>' },
    global: { plugins: withParts ? [router, parts] : [router] },
  })
  await flushPromises()
  return w
}

describe('AppLayout (페이지 틀)', () => {
  it('헤더와 main을 그리고 본문은 main 안에 둔다', async () => {
    await render()
    expect(w!.findAll('header')).toHaveLength(1)
    expect(w!.get('main').text()).toContain('본문')
  })

  it('맨 앞에 "본문으로 건너뛰기" 링크를 두고 main으로 이어준다', async () => {
    await render()
    const skip = w!.get('a')
    expect(skip.text()).toBe('본문으로 건너뛰기')
    expect(skip.attributes('href')).toBe('#main')
    expect(w!.get('main').attributes('id')).toBe('main')
  })

  it('tone="page"면 정보 화면 바탕(bg-page), 기본은 흰 바탕이다', async () => {
    expect((await render()).classes()).toContain('bg-surface')
    w!.unmount()
    expect((await render({ props: { tone: 'page' } })).classes()).toContain('bg-page')
  })

  it('fill이면 main이 헤더 아래 남은 높이를 채운다 (홈 랜딩)', async () => {
    await render({ props: { fill: true } })
    expect(w!.classes()).toEqual(expect.arrayContaining(['flex', 'flex-col']))
    expect(w!.get('main').classes()).toEqual(expect.arrayContaining(['flex', 'flex-1', 'flex-col']))
  })
})

describe('AppLayout 전역 헤더 (MVP-H03·CMP-01)', () => {
  it('화면이 메뉴를 넘기지 않아도 메뉴 4개를 보여준다', async () => {
    await render()
    expect(w!.findAll('nav[aria-label="주 메뉴"] a').map((a) => a.text())).toEqual([
      '투자 스타일 테스트',
      'ETF 둘러보기',
      'ETF 비교',
      '커뮤니티',
    ])
  })

  it('앱이 넘긴 검색창은 검색 역할 form 안에, 계정 영역은 헤더 끝에 둔다', async () => {
    await render()
    expect(w!.find('header form[role="search"] input[type="search"]').exists()).toBe(true)
    expect(w!.get('header').text()).toContain('로그인')
  })

  it('넘긴 부품이 없으면 검색창·계정 영역 없이 로고와 메뉴만 그린다', async () => {
    await render({ withParts: false })
    expect(w!.find('header form').exists()).toBe(false)
    expect(w!.findAll('nav[aria-label="주 메뉴"] a')).toHaveLength(4)
  })
})
