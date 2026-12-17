import { afterEach, describe, expect, it } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'

import AppHeader from './AppHeader.vue'

const Empty = { template: '<div />' }
let w: VueWrapper | undefined
let router: Router

async function mountAt(path: string) {
  router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/:pathMatch(.*)*', component: Empty }],
  })
  await router.push(path)
  w = mount(AppHeader, {
    slots: {
      search: '<input type="search" aria-label="검색" />',
      account: '<a href="/login">로그인</a>',
    },
    global: { plugins: [router] },
    attachTo: document.body,
  })
  await flushPromises()
  return w
}

const navLinks = () => w!.findAll('nav[aria-label="주 메뉴"] a')
const current = () => w!.findAll('nav[aria-label="주 메뉴"] [aria-current="page"]')

afterEach(() => w?.unmount())

describe('AppHeader (전역 헤더, MVP-H03·CMP-01)', () => {
  it('로고·검색·메뉴 4개·계정 영역을 그린다', async () => {
    await mountAt('/')
    expect(w!.find('header').exists()).toBe(true)
    expect(w!.find('input[type="search"]').exists()).toBe(true)
    expect(navLinks().map((a) => [a.text(), a.attributes('href')])).toEqual([
      ['ETF 둘러보기', '/etfs'],
      ['ETF 비교', '/compare'],
      ['투자 스타일 테스트', '/test'],
      ['커뮤니티', '/community'],
    ])
    expect(w!.text()).toContain('로그인')
  })

  it('로고는 랜딩(/)으로 가는 링크이고 이름은 "ssafy ETF 홈"이다', async () => {
    await mountAt('/community')
    const logo = w!.get('a[aria-label="ssafy ETF 홈"]')
    expect(logo.attributes('href')).toBe('/')
    expect(logo.text()).toBe('ssafy ETF')
    await logo.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/')
  })

  it('ETF 상세에서는 ETF 둘러보기만 활성(aria-current="page")으로 강조한다', async () => {
    await mountAt('/etf/0001')
    expect(current().map((a) => a.text())).toEqual(['ETF 둘러보기'])
    const [etfs, compare] = navLinks()
    expect(etfs!.classes()).toContain('text-ink')
    expect(compare!.classes()).not.toContain('text-ink')
  })

  it.each(['/compare', '/compare?codes=069500,360750'])(
    '%s에서는 ETF 비교 하나만 활성이다',
    async (path) => {
      await mountAt(path)
      expect(current().map((a) => a.text())).toEqual(['ETF 비교'])
    },
  )

  it('ETF 비교를 누르면 /compare로 간다', async () => {
    await mountAt('/')
    await navLinks()[1]!.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/compare')
    expect(current().map((a) => a.text())).toEqual(['ETF 비교'])
  })

  it('커뮤니티 글 화면에서는 커뮤니티 하나만 활성이다', async () => {
    await mountAt('/community/12')
    expect(current().map((a) => a.text())).toEqual(['커뮤니티'])
  })

  it('랜딩에서는 어느 메뉴도 활성이 아니다', async () => {
    await mountAt('/')
    expect(current()).toHaveLength(0)
  })

  it('메뉴를 누르면 그 경로로 가고 활성 메뉴가 바뀐다', async () => {
    await mountAt('/')
    await navLinks()[0]!.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/etfs')
    expect(current().map((a) => a.text())).toEqual(['ETF 둘러보기'])
  })

  it('Tab 순서는 로고 → 검색 → 메뉴 → 로그인이다', async () => {
    await mountAt('/')
    const order = w!
      .findAll('a, input, button')
      .map((el) => el.attributes('aria-label') ?? el.text())
    expect(order).toEqual([
      'ssafy ETF 홈',
      '검색',
      'ETF 둘러보기',
      'ETF 비교',
      '투자 스타일 테스트',
      '커뮤니티',
      '로그인',
    ])
  })

  // jsdom은 폭을 재지 못하므로 배치 클래스로 확인한다. 실제 폭별 측정은 #334 PR에 남겼다
  it('데스크톱에서 메뉴는 줄어들지 않고, 검색칸이 남는 폭에 맞춰 줄어든다', async () => {
    await mountAt('/')
    const nav = w!.get('nav[aria-label="주 메뉴"]')
    expect(nav.classes()).toContain('desktop:shrink-0')
    const search = w!.get('input[type="search"]').element.parentElement!
    expect(search.className.split(' ')).toEqual(
      expect.arrayContaining(['desktop:min-w-0', 'desktop:flex-1', 'desktop:max-w-sm']),
    )
  })

  it('색·글꼴은 디자인 토큰 클래스만 쓰고 임의 값([…])을 쓰지 않는다', async () => {
    await mountAt('/etfs')
    expect(w!.html()).not.toMatch(/class="[^"]*\[/)
  })
})
