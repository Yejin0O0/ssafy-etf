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
      ['투자 스타일 테스트', '/test'],
      ['ETF 둘러보기', '/etfs'],
      ['ETF 비교', '/compare'],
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
    const [, etfs, compare] = navLinks()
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
    await navLinks()[2]!.trigger('click')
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
    await navLinks()[1]!.trigger('click')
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
      '투자 스타일 테스트',
      'ETF 둘러보기',
      'ETF 비교',
      '커뮤니티',
      '로그인',
    ])
  })

  it('모바일도 데스크톱과 같은 메뉴 목록 하나를 써서 첫 항목이 투자 스타일 테스트다', async () => {
    await mountAt('/')
    expect(w!.findAll('nav')).toHaveLength(1)
    expect(navLinks()[0]!.text()).toBe('투자 스타일 테스트')
  })

  describe('투자 스타일 테스트 강조', () => {
    const dot = (a: ReturnType<typeof navLinks>[number]) =>
      a.find('[data-testid="nav-emphasis-dot"]')

    it('투자 스타일 테스트에만 accent 점과 굵은 글자가 있다', async () => {
      await mountAt('/etfs')
      const [test, ...others] = navLinks()
      expect(dot(test!).exists()).toBe(true)
      expect(dot(test!).classes()).toContain('bg-accent')
      expect(dot(test!).attributes('aria-hidden')).toBe('true')
      expect(test!.classes()).toContain('font-bold')
      for (const a of others) {
        expect(dot(a).exists()).toBe(false)
        expect(a.classes()).not.toContain('font-bold')
      }
    })

    it('버튼 모양(바탕색·테두리·둥근 모서리)이 아니다', async () => {
      await mountAt('/etfs')
      const classes = navLinks()[0]!.classes()
      expect(classes.filter((c) => /^(bg-|border|rounded)/.test(c))).toEqual([])
    })

    it.each(['/etfs', '/test'])(
      '%s에서 글자 색은 대비 4.5:1 이상인 잉크 색이고 accent가 아니다',
      async (path) => {
        await mountAt(path)
        const classes = navLinks()[0]!.classes()
        expect(classes.some((c) => c === 'text-ink' || c === 'text-ink-label')).toBe(true)
        expect(classes).not.toContain('text-accent')
      },
    )

    it.each(['/test', '/test/result'])('%s에서는 강조와 활성 표시가 함께 보인다', async (path) => {
      await mountAt(path)
      const test = navLinks()[0]!
      expect(current().map((a) => a.text())).toEqual(['투자 스타일 테스트'])
      expect(dot(test).exists()).toBe(true)
      expect(test.classes()).toEqual(expect.arrayContaining(['font-extrabold', 'text-ink']))
    })

    it('다른 화면에서는 강조만 보이고 활성 표시는 없다', async () => {
      await mountAt('/etfs')
      const test = navLinks()[0]!
      expect(test.attributes('aria-current')).toBeUndefined()
      expect(dot(test).exists()).toBe(true)
      expect(test.classes()).toContain('text-ink-label')
      expect(test.classes()).not.toContain('font-extrabold')
    })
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
