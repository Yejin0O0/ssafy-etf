import { flushPromises } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { useAuthStore } from '@/features/auth'
import { guardPendingRating } from './pendingRatingGuard'
import { peekPendingRatingTicker, savePendingRating } from './pendingRatingStorage'

const page = { template: '<div />' }
const PATHS = [
  '/',
  '/etfs',
  '/etf/:ticker',
  '/login',
  '/signup',
  '/signup/kakao',
  '/auth/callback',
  '/password/forgot',
  '/password/reset',
  '/community',
]

let router: Router

beforeEach(() => {
  setActivePinia(createPinia())
  router = createRouter({
    history: createMemoryHistory(),
    routes: PATHS.map((path) => ({
      path,
      name: path === '/etf/:ticker' ? 'etf-detail' : undefined,
      component: page,
    })),
  })
  guardPendingRating(router)
})

afterEach(() => sessionStorage.clear())

async function go(path: string) {
  await router.push(path)
  await flushPromises()
}

describe('로그인 뒤 이어서 반영할 평가 선택의 보관 (#239)', () => {
  it('로그인 화면으로 가는 동안은 보관한 선택을 유지한다', async () => {
    await go('/etf/000000')
    savePendingRating({ ticker: '000000', choice: 'LIKE' })

    await go('/login?returnTo=%2Fetf%2F000000')

    expect(peekPendingRatingTicker()).toBe('000000')
  })

  it.each([
    ['/login', '/signup'],
    ['/signup', '/login'],
    ['/login', '/auth/callback'],
    ['/auth/callback', '/signup/kakao'],
    ['/login', '/password/forgot'],
    ['/password/forgot', '/password/reset'],
    ['/password/reset', '/login'],
  ])('인증 화면 사이 이동(%s → %s)이면 유지한다', async (from, to) => {
    await go(from)
    savePendingRating({ ticker: '000000', choice: 'LIKE' })

    await go(to)

    expect(peekPendingRatingTicker()).toBe('000000')
  })

  it.each(['/', '/etfs', '/community', '/etf/111111'])(
    '인증 화면에서 다른 화면 %s에 도착하면 지운다',
    async (path) => {
      useAuthStore().setAccessToken('test-access')
      await go('/login')
      savePendingRating({ ticker: '000000', choice: 'LIKE' })

      await go(path)

      expect(peekPendingRatingTicker()).toBeNull()
    },
  )

  it('로그인한 상태로 그 ETF의 상세에 도착하면 유지해 페이지가 반영하게 한다', async () => {
    await go('/login')
    savePendingRating({ ticker: '000000', choice: 'LIKE' })
    useAuthStore().setAccessToken('test-access')

    await go('/etf/000000')

    expect(peekPendingRatingTicker()).toBe('000000')
  })

  it('비회원으로 그 ETF의 상세에 도착하면 지운다', async () => {
    await go('/login')
    savePendingRating({ ticker: '000000', choice: 'LIKE' })

    await go('/etf/000000')

    expect(peekPendingRatingTicker()).toBeNull()
  })

  it('인증 복원 중이면 끝난 뒤 판단한다. 복원 결과가 로그인이면 유지한다', async () => {
    await go('/auth/callback')
    savePendingRating({ ticker: '000000', choice: 'LIKE' })
    const auth = useAuthStore()
    let finish!: () => void
    vi.spyOn(auth, 'whenRestored').mockReturnValue(new Promise<void>((r) => (finish = r)))

    await go('/etf/000000')
    expect(peekPendingRatingTicker()).toBe('000000')

    auth.setAccessToken('test-access')
    finish()
    await flushPromises()
    expect(peekPendingRatingTicker()).toBe('000000')
  })

  it('인증 복원 중이면 끝난 뒤 판단한다. 복원 결과가 비회원이면 지운다', async () => {
    await go('/auth/callback')
    savePendingRating({ ticker: '000000', choice: 'LIKE' })
    const auth = useAuthStore()
    let finish!: () => void
    vi.spyOn(auth, 'whenRestored').mockReturnValue(new Promise<void>((r) => (finish = r)))

    await go('/etf/000000')
    expect(peekPendingRatingTicker()).toBe('000000')

    finish()
    await flushPromises()
    expect(peekPendingRatingTicker()).toBeNull()
  })

  it('복원 대기 중 로그인 화면으로 옮겨 새로 저장한 선택은 복원이 끝나 비회원이어도 지우지 않는다', async () => {
    await go('/auth/callback')
    savePendingRating({ ticker: '000000', choice: 'LIKE' })
    const auth = useAuthStore()
    let finish!: () => void
    vi.spyOn(auth, 'whenRestored').mockReturnValue(new Promise<void>((r) => (finish = r)))

    await go('/etf/000000')
    await go('/login')
    savePendingRating({ ticker: '000000', choice: 'DISLIKE' })

    finish()
    await flushPromises()
    expect(peekPendingRatingTicker()).toBe('000000')
  })

  it('복원 대기 중 새 선택을 저장하고 로그인 화면으로 이동을 요청하면, 이동이 끝나기 전에 복원이 끝나도 새 선택은 지우지 않는다', async () => {
    await go('/auth/callback')
    savePendingRating({ ticker: '000000', choice: 'LIKE' })
    const auth = useAuthStore()
    let finish!: () => void
    const restoring = new Promise<void>((r) => (finish = r))
    vi.spyOn(auth, 'whenRestored').mockReturnValue(restoring)
    await go('/etf/000000')
    // 앱 라우터처럼 이동도 인증 복원을 기다린다
    router.beforeEach(() => restoring)

    // 상세 화면은 선택을 먼저 저장하고 로그인 화면 이동을 요청한다. 이동은 복원이 끝나야 완료된다
    savePendingRating({ ticker: '000000', choice: 'DISLIKE' })
    const moving = router.push('/login')
    finish()
    await moving
    await flushPromises()

    expect(peekPendingRatingTicker()).toBe('000000')
  })

  it('보관한 선택이 없으면 아무 일도 없다', async () => {
    await go('/login')
    await go('/etfs')

    expect(peekPendingRatingTicker()).toBeNull()
  })
})
