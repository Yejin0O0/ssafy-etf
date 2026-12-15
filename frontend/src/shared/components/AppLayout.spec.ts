import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'

import { useAuthStore } from '@/features/auth'
import { http } from '@/shared/api'
import AppLayout from './AppLayout.vue'

const suggestion = {
  ticker: '000001',
  name: '테스트ETF 미국대표',
  assetClass: 'STOCK',
  region: 'US',
  yieldMultiple: 1,
  shortTermCash: false,
  riskLevel: 3,
  totalFee: 0.0005,
  netAssets: 50_000_000_000,
  closePrice: 10_000,
  changeRate: 0.001,
  tradeValue: 1_000_000_000,
  stale: false,
  missingReasons: {},
  matchType: 'CONTAINS',
}
const myInfo = {
  memberId: 7,
  email: 'tester@example.com',
  nickname: '테스트회원',
  provider: 'EMAIL',
}

let w: VueWrapper | undefined
let router: Router
let queries: QueryClient

afterEach(() => {
  w?.unmount()
  w = undefined
  queries?.clear()
  vi.restoreAllMocks()
})

/** 닉네임 조회는 `me` 결과(없으면 끝나지 않음, 'error'면 실패)를 돌려준다 */
async function render({
  path = '/community',
  loggedIn = false,
  me = myInfo as typeof myInfo | 'error' | 'pending',
  props = {},
  slots = {},
} = {}) {
  vi.spyOn(http, 'get').mockImplementation(async (url: string) => {
    if (url.endsWith('/members/me')) {
      if (me === 'pending') return new Promise(() => {})
      if (me === 'error') throw new Error('조회 실패')
      return { data: me }
    }
    return {
      data: {
        items: [suggestion],
        baseDate: '2026-12-04',
        page: { number: 0, size: 5, hasNext: false, totalCount: 1 },
      },
    }
  })
  const pinia = createPinia()
  setActivePinia(pinia)
  if (loggedIn) useAuthStore().setAccessToken('test-access')
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/:pathMatch(.*)*', component: { template: '<div />' } }],
  })
  await router.push(path)
  w = mount(AppLayout, {
    props,
    slots: { default: '<p>본문</p>', ...slots },
    global: { plugins: [pinia, router, [VueQueryPlugin, { queryClient: queries }]] },
    attachTo: document.body,
  })
  await flushPromises()
  return w
}

const searchInput = () => w!.get('header form[role="search"] input[type="search"]')
async function typeAndEnter(value: string, keys: string[] = []) {
  const input = searchInput()
  await input.trigger('focus')
  await input.setValue(value)
  await flushPromises()
  for (const key of keys) await input.trigger('keydown', { key })
  await input.trigger('keydown', { key: 'Enter' })
  await flushPromises()
}
const loginButton = () => w!.findAll('header a').find((a) => a.text() === '로그인')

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

describe('AppLayout 전역 헤더 (MVP-H03)', () => {
  it('화면이 메뉴를 넘기지 않아도 메뉴 3개를 보여준다', async () => {
    await render()
    expect(w!.findAll('nav[aria-label="주 메뉴"] a').map((a) => a.text())).toEqual([
      'ETF 둘러보기',
      '투자 스타일 테스트',
      '커뮤니티',
    ])
  })

  describe('검색 바', () => {
    it('검색 역할 form 안에 이름이 붙은 search 입력칸이 있다', async () => {
      await render()
      expect(searchInput().attributes('aria-label')).toBe('ETF 이름이나 종목코드 검색')
      expect(searchInput().attributes('placeholder')).toBe('ETF 이름이나 종목코드')
    })

    it('항목을 고르지 않고 Enter를 누르면 검색어를 붙여 ETF 목록 화면으로 간다', async () => {
      await render({ path: '/community' })
      await typeAndEnter('삼성')
      expect(router.currentRoute.value.fullPath).toBe(`/etfs?q=${encodeURIComponent('삼성')}`)
    })

    it('드롭다운에서 방향키로 항목을 고르고 Enter를 누르면 그 ETF 상세 화면으로 간다', async () => {
      await render({ path: '/community' })
      await typeAndEnter('테스트', ['ArrowDown'])
      expect(router.currentRoute.value.fullPath).toBe('/etf/000001')
    })

    it('공백만 입력하고 Enter를 누르면 아무 일도 없다', async () => {
      await render({ path: '/community' })
      await typeAndEnter('   ')
      expect(router.currentRoute.value.fullPath).toBe('/community')
    })
  })

  describe('비로그인', () => {
    it('로그인 버튼은 지금 화면을 돌아갈 곳으로 담아 로그인 화면으로 간다', async () => {
      await render({ path: '/community?page=2' })
      expect(loginButton()!.attributes('href')).toBe(
        `/login?returnTo=${encodeURIComponent('/community?page=2')}`,
      )
      await loginButton()!.trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.fullPath).toBe(
        `/login?returnTo=${encodeURIComponent('/community?page=2')}`,
      )
    })

    it('로그인 버튼은 Space 키로도 누를 수 있다', async () => {
      await render({ path: '/community' })
      await loginButton()!.trigger('keydown', { key: ' ' })
      await flushPromises()
      expect(router.currentRoute.value.path).toBe('/login')
      expect(router.currentRoute.value.query.returnTo).toBe('/community')
    })

    it.each(['/login', '/signup'])('%s에서는 돌아갈 곳 없이 로그인 화면으로 간다', async (path) => {
      await render({ path })
      expect(loginButton()!.attributes('href')).toBe('/login')
    })
  })

  describe('로그인', () => {
    it('로그인 버튼 대신 닉네임 메뉴를 보여주고, 메뉴에 내 정보와 로그아웃이 있다', async () => {
      await render({ loggedIn: true })
      expect(loginButton()).toBeUndefined()
      const trigger = w!.get('header button[aria-haspopup="menu"]')
      expect(trigger.text()).toContain('테스트회원')
      await trigger.trigger('click')
      const items = w!.findAll('[role="menuitem"]')
      expect(items.map((i) => i.text())).toEqual(['내 정보', '로그아웃'])
      expect(items[0]!.attributes('href')).toBe('/me')
    })

    it('로그아웃을 누르면 로그아웃을 요청한다', async () => {
      const post = vi.spyOn(http, 'post').mockResolvedValue({ data: null })
      await render({ loggedIn: true })
      await w!.get('header button[aria-haspopup="menu"]').trigger('click')
      await w!.findAll('[role="menuitem"]').at(-1)!.trigger('click')
      await flushPromises()
      expect(post.mock.calls.some(([url]) => String(url).includes('logout'))).toBe(true)
    })

    it.each(['pending', 'error'] as const)(
      '닉네임을 아직 모르면(%s) 내 정보로 가는 사용자 아이콘을 보여준다',
      async (me) => {
        await render({ loggedIn: true, me })
        expect(loginButton()).toBeUndefined()
        expect(w!.get('header a[aria-label="내 정보"]').attributes('href')).toBe('/me')
      },
    )

    it('로그인이 끝나면 로그인 버튼으로 바뀐다', async () => {
      await render({ loggedIn: true })
      useAuthStore().logout()
      await flushPromises()
      expect(loginButton()).toBeDefined()
      expect(w!.find('header button[aria-haspopup="menu"]').exists()).toBe(false)
    })
  })
})
