import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'

import { useAuthStore } from '@/features/auth'
import { http } from '@/shared/api'
import AppLayout from '@/shared/components/AppLayout.vue'
import { appHeader } from './appHeader'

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
    global: { plugins: [pinia, router, [VueQueryPlugin, { queryClient: queries }], appHeader] },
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

// 앱이 AppLayout에 넘기는 전역 헤더 검색창·계정 영역 (main.ts의 appHeader)
describe('전역 헤더 검색창·계정 영역 (MVP-H03)', () => {
  describe('검색 바', () => {
    it('검색 역할 form 안에 이름이 붙은 search 입력칸이 있다', async () => {
      await render()
      expect(searchInput().attributes('aria-label')).toBe('ETF 이름이나 원하는 조건으로 검색')
      expect(searchInput().attributes('placeholder')).toBe('예: 배당 많이 주는 반도체')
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
    it('비회원 헤더에는 닉네임 메뉴와 관심 ETF 항목이 없고 로그인 버튼만 있다', async () => {
      await render()
      expect(loginButton()).toBeDefined()
      expect(w!.find('header button[aria-haspopup="menu"]').exists()).toBe(false)
      expect(w!.get('header').text()).not.toContain('관심 ETF')
    })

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

    it('로그인 버튼은 Space 키로도 누를 수 있고, 버튼처럼 키를 뗄 때 한 번만 이동한다', async () => {
      await render({ path: '/community' })
      const push = vi.spyOn(router, 'push')
      await loginButton()!.trigger('keydown', { key: ' ' })
      await loginButton()!.trigger('keydown', { key: ' ', repeat: true })
      expect(push).not.toHaveBeenCalled()
      await loginButton()!.trigger('keyup', { key: ' ' })
      await flushPromises()
      expect(push).toHaveBeenCalledTimes(1)
      expect(router.currentRoute.value.path).toBe('/login')
      expect(router.currentRoute.value.query.returnTo).toBe('/community')
    })

    it.each(['/login', '/signup'])('%s에서는 돌아갈 곳 없이 로그인 화면으로 간다', async (path) => {
      await render({ path })
      expect(loginButton()!.attributes('href')).toBe('/login')
    })

    it.each(['/login', '/signup'])(
      '%s에 돌아갈 곳이 있으면 그 돌아갈 곳을 이어 간다',
      async (path) => {
        await render({ path: `${path}?returnTo=${encodeURIComponent('/community')}` })
        expect(loginButton()!.attributes('href')).toBe(
          `/login?returnTo=${encodeURIComponent('/community')}`,
        )
      },
    )

    it('비밀번호 재설정 화면에서는 링크의 토큰을 돌아갈 곳으로 넘기지 않는다', async () => {
      await render({ path: '/password/reset?token=test-token' })
      expect(loginButton()!.attributes('href')).toBe('/login')
    })
  })

  describe('로그인', () => {
    it('로그인 버튼 대신 닉네임 메뉴를 보여주고, 메뉴에 내 정보·관심 ETF·로그아웃이 순서대로 있다', async () => {
      await render({ loggedIn: true })
      expect(loginButton()).toBeUndefined()
      const trigger = w!.get('header button[aria-haspopup="menu"]')
      expect(trigger.text()).toContain('테스트회원')
      await trigger.trigger('click')
      const items = w!.findAll('[role="menuitem"]')
      expect(items.map((i) => i.text())).toEqual(['내 정보', '관심 ETF', '로그아웃'])
      expect(items[0]!.attributes('href')).toBe('/me')
      expect(items[1]!.attributes('href')).toBe('/interest-etfs')
    })

    it('닉네임 메뉴에서 관심 ETF를 누르면 관심 ETF 페이지로 가고 메뉴가 닫힌다', async () => {
      await render({ loggedIn: true })
      await w!.get('header button[aria-haspopup="menu"]').trigger('click')
      const item = w!.findAll('[role="menuitem"]').find((i) => i.text() === '관심 ETF')
      expect(item).toBeDefined()
      await item!.trigger('click')
      await flushPromises()
      expect(router.currentRoute.value.path).toBe('/interest-etfs')
      expect(w!.find('[role="menu"]').exists()).toBe(false)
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
        // 닉네임 메뉴가 없는 동안은 관심 ETF 진입점도 없다 (MVP-W04)
        expect(w!.get('header').text()).not.toContain('관심 ETF')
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
