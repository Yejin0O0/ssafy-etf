import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { useAuthStore } from '@/features/auth'
import { ApiError, http } from '@/shared/api'
import { fetchEtfRating, putEtfRating } from '../api/evaluationApi'
import {
  peekPendingRatingTicker,
  savePendingRating,
  takePendingRating,
} from '../pendingRatingStorage'
import { guardPendingRating } from '../pendingRatingGuard'
import type { EtfRatingResult } from '../types'
import EtfRatingSection from './EtfRatingSection.vue'

vi.mock('../api/evaluationApi', () => ({
  fetchEtfRating: vi.fn<typeof fetchEtfRating>(),
  putEtfRating: vi.fn<typeof putEtfRating>(),
}))
vi.mock('@/shared/composables/useToast', () => ({
  useToast: () => ({ show: vi.fn<(message: string) => number>() }),
}))

const result = (overrides: Partial<EtfRatingResult> = {}): EtfRatingResult => ({
  totalCount: 6,
  likeCount: 4,
  demoIncluded: false,
  myRating: null,
  ...overrides,
})

let wrapper: VueWrapper | undefined
afterEach(() => {
  sessionStorage.clear()
  wrapper?.unmount()
  wrapper = undefined
  document.body.innerHTML = ''
})

async function setup({ loggedIn = true, isDelisted = false } = {}) {
  const pinia = createPinia()
  setActivePinia(pinia)
  if (loggedIn) useAuthStore().setAccessToken('test-access')
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/etf/:ticker', component: { template: '<div />' } },
      { path: '/login', component: { template: '<div />' } },
    ],
  })
  await router.push('/etf/000000')
  await router.isReady()
  const push = vi.spyOn(router, 'push')
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  wrapper = mount(EtfRatingSection, {
    props: { ticker: '000000', isDelisted },
    attachTo: document.body,
    global: { plugins: [pinia, router, [VueQueryPlugin, { queryClient }]] },
  })
  await flushPromises()
  return { wrapper, push }
}

const button = (w: VueWrapper, rating: 'LIKE' | 'DISLIKE') =>
  w.get<HTMLButtonElement>(`[data-rating="${rating}"]`)
const dialogButton = (label: string) =>
  [...document.querySelectorAll('button')].find((b) => b.textContent?.trim() === label)!
const checkbox = (w: VueWrapper) => w.get<HTMLInputElement>('input[type="checkbox"]')

describe('EtfRatingSection', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    vi.mocked(fetchEtfRating).mockResolvedValue(result())
  })

  it('보유 확인에 체크하지 않으면 좋아요·별로예요를 누를 수 없고, 체크하면 누를 수 있다', async () => {
    const { wrapper: w } = await setup()
    expect(w.text()).toContain('이 ETF를 보유해 봤어요')
    expect(button(w, 'LIKE').element.disabled).toBe(true)
    expect(button(w, 'DISLIKE').element.disabled).toBe(true)

    await checkbox(w).setValue(true)

    expect(button(w, 'LIKE').element.disabled).toBe(false)
    expect(button(w, 'DISLIKE').element.disabled).toBe(false)
  })

  it('내 평가가 있으면 보유 확인을 켠 채로 시작하고 그 버튼이 눌린 상태로 보인다', async () => {
    vi.mocked(fetchEtfRating).mockResolvedValue(result({ myRating: 'DISLIKE' }))
    const { wrapper: w } = await setup()

    expect(checkbox(w).element.checked).toBe(true)
    expect(button(w, 'DISLIKE').attributes('aria-pressed')).toBe('true')
    expect(button(w, 'LIKE').attributes('aria-pressed')).toBe('false')
    expect(button(w, 'LIKE').element.disabled).toBe(false)
  })

  it('좋아요를 누르면 LIKE를 보내고 응답의 결과 문구와 내 평가가 보인다', async () => {
    vi.mocked(putEtfRating).mockResolvedValue(
      result({ totalCount: 7, likeCount: 5, myRating: 'LIKE' }),
    )
    const { wrapper: w } = await setup()
    await checkbox(w).setValue(true)

    await button(w, 'LIKE').trigger('click')
    await flushPromises()

    expect(putEtfRating).toHaveBeenCalledWith('000000', 'LIKE', expect.anything())
    expect(button(w, 'LIKE').attributes('aria-pressed')).toBe('true')
    expect(w.get('[data-testid="rating-summary"]').text()).toBe(
      '보유해 본 7명 중 71%가 좋게 평가했어요 (본인 응답 기준)',
    )
  })

  it('같은 버튼을 다시 누르면 평가가 취소되고, 반대 버튼을 누르면 바뀐다', async () => {
    vi.mocked(fetchEtfRating).mockResolvedValue(result({ myRating: 'LIKE' }))
    vi.mocked(putEtfRating).mockResolvedValueOnce(
      result({ myRating: null, totalCount: 5, likeCount: 3 }),
    )
    vi.mocked(putEtfRating).mockResolvedValueOnce(result({ myRating: 'DISLIKE' }))
    const { wrapper: w } = await setup()

    await button(w, 'LIKE').trigger('click')
    await flushPromises()
    expect(vi.mocked(putEtfRating).mock.calls[0]?.[1]).toBe('NONE')
    expect(button(w, 'LIKE').attributes('aria-pressed')).toBe('false')

    await button(w, 'DISLIKE').trigger('click')
    await flushPromises()
    expect(vi.mocked(putEtfRating).mock.calls[1]?.[1]).toBe('DISLIKE')
    expect(button(w, 'DISLIKE').attributes('aria-pressed')).toBe('true')
  })

  it('비회원이 누르면 보내지 않고 로그인 안내가 뜨며, [로그인]을 누르면 선택을 탭에 두고 현재 경로를 돌아올 곳으로 로그인 화면에 간다', async () => {
    const { wrapper: w, push } = await setup({ loggedIn: false })
    await checkbox(w).setValue(true)

    await button(w, 'LIKE').trigger('click')
    await flushPromises()

    expect(putEtfRating).not.toHaveBeenCalled()
    expect(document.body.textContent).toContain('로그인이 필요해요')
    expect(peekPendingRatingTicker()).toBeNull()
    dialogButton('로그인').click()
    await flushPromises()
    expect(push).toHaveBeenCalledWith('/login?returnTo=%2Fetf%2F000000')
    expect(takePendingRating('000000')).toBe('LIKE')
  })

  it('비회원이 별로예요를 누르고 [로그인]을 누르면 DISLIKE를 두고, 마지막에 누른 버튼을 둔다', async () => {
    const { wrapper: w } = await setup({ loggedIn: false })
    await checkbox(w).setValue(true)

    await button(w, 'LIKE').trigger('click')
    await flushPromises()
    dialogButton('취소').click()
    await flushPromises()
    await button(w, 'DISLIKE').trigger('click')
    await flushPromises()
    dialogButton('로그인').click()
    await flushPromises()

    expect(takePendingRating('000000')).toBe('DISLIKE')
  })

  it('비회원이 로그인 안내에서 [취소]를 누르면 선택을 저장하지 않고 이동하지 않는다', async () => {
    const { wrapper: w, push } = await setup({ loggedIn: false })
    await checkbox(w).setValue(true)

    await button(w, 'LIKE').trigger('click')
    await flushPromises()
    dialogButton('취소').click()
    await flushPromises()

    expect(peekPendingRatingTicker()).toBeNull()
    expect(push).not.toHaveBeenCalled()
    expect(putEtfRating).not.toHaveBeenCalled()
  })

  it('비회원이 A에서 로그인 안내를 연 채 같은 화면에서 B로 바뀌면 안내와 A의 선택이 사라져 B에 저장되지 않는다', async () => {
    const { wrapper: w } = await setup({ loggedIn: false })
    await checkbox(w).setValue(true)
    await button(w, 'LIKE').trigger('click')
    await flushPromises()
    expect(document.body.textContent).toContain('로그인이 필요해요')

    // 같은 상세 컴포넌트를 재사용한 채 이미 받아 둔 다른 종목으로 바뀐다
    await w.setProps({ ticker: '000001' })
    await flushPromises()

    const loginButton = [...document.querySelectorAll('button')].find(
      (b) => b.textContent?.trim() === '로그인',
    )
    loginButton?.click()
    await flushPromises()
    expect(document.body.textContent).not.toContain('로그인이 필요해요')
    expect(peekPendingRatingTicker()).toBeNull()

    // B에서 새로 고른 선택은 B로 둔다
    await checkbox(w).setValue(true)
    await button(w, 'DISLIKE').trigger('click')
    await flushPromises()
    dialogButton('로그인').click()
    await flushPromises()
    expect(takePendingRating('000001')).toBe('DISLIKE')
  })

  describe('로그인 뒤 평가 이어서 반영 (#239)', () => {
    const httpCalls = () =>
      (['get', 'post', 'put', 'patch', 'delete'] as const).flatMap((method) =>
        vi.mocked(http[method]).mock.calls.map(([url]) => `${method} ${url}`),
      )

    afterEach(() => vi.restoreAllMocks())

    beforeEach(() => {
      for (const method of ['get', 'post', 'put', 'patch', 'delete'] as const)
        vi.spyOn(http, method).mockRejectedValue(new Error('평가 외 요청은 보내지 않는다'))
    })

    it('로그인 상태로 그 ETF의 상세에 돌아오면 저장한 선택을 PUT LIKE로 한 번 반영하고 저장소를 비우며 화면은 좋아요다', async () => {
      savePendingRating({ ticker: '000000', choice: 'LIKE' })
      vi.mocked(putEtfRating).mockResolvedValue(
        result({ totalCount: 7, likeCount: 5, myRating: 'LIKE' }),
      )

      const { wrapper: w } = await setup()

      expect(putEtfRating).toHaveBeenCalledTimes(1)
      expect(putEtfRating).toHaveBeenCalledWith('000000', 'LIKE', expect.anything())
      expect(peekPendingRatingTicker()).toBeNull()
      expect(button(w, 'LIKE').attributes('aria-pressed')).toBe('true')
      expect(checkbox(w).element.checked).toBe(true)
      expect(w.get('[data-testid="rating-summary"]').text()).toBe(
        '보유해 본 7명 중 71%가 좋게 평가했어요 (본인 응답 기준)',
      )
      expect(httpCalls()).toEqual([])
    })

    it('DISLIKE를 두었으면 DISLIKE로 반영한다', async () => {
      savePendingRating({ ticker: '000000', choice: 'DISLIKE' })
      vi.mocked(putEtfRating).mockResolvedValue(result({ myRating: 'DISLIKE' }))

      const { wrapper: w } = await setup()

      expect(putEtfRating).toHaveBeenCalledWith('000000', 'DISLIKE', expect.anything())
      expect(button(w, 'DISLIKE').attributes('aria-pressed')).toBe('true')
    })

    it('다시 마운트해도 PUT을 또 보내지 않는다', async () => {
      savePendingRating({ ticker: '000000', choice: 'LIKE' })
      vi.mocked(putEtfRating).mockResolvedValue(result({ myRating: 'LIKE' }))
      const { wrapper: first } = await setup()
      first.unmount()
      // 저장소가 남아 있다면 평가 없음에서 다시 PUT이 나가므로, 지워졌는지를 이 테스트가 가른다
      vi.mocked(fetchEtfRating).mockResolvedValue(result({ myRating: null }))

      await setup()

      expect(putEtfRating).toHaveBeenCalledTimes(1)
    })

    it('상장폐지 ETF로 돌아오면 PUT 없이 선택만 지운다', async () => {
      savePendingRating({ ticker: '000000', choice: 'LIKE' })

      await setup({ isDelisted: true })

      expect(putEtfRating).not.toHaveBeenCalled()
      expect(fetchEtfRating).not.toHaveBeenCalled()
      expect(peekPendingRatingTicker()).toBeNull()
    })

    it('다른 ETF의 선택이면 반영하지 않고 지운다', async () => {
      savePendingRating({ ticker: '111111', choice: 'LIKE' })

      await setup()

      expect(putEtfRating).not.toHaveBeenCalled()
      expect(peekPendingRatingTicker()).toBeNull()
    })

    it('비회원으로 마운트하면 보내지 않는다(지우는 것은 라우터 훅이 판단한다)', async () => {
      savePendingRating({ ticker: '000000', choice: 'LIKE' })

      await setup({ loggedIn: false })

      expect(putEtfRating).not.toHaveBeenCalled()
    })

    it('로그인을 취소하면(로그인 화면에서 다른 화면으로 이동) 선택이 지워지고, 이후 로그인해 같은 ETF에 와도 보내지 않는다', async () => {
      const pinia = createPinia()
      setActivePinia(pinia)
      const router = createRouter({
        history: createMemoryHistory(),
        routes: ['/', '/login', '/etf/:ticker'].map((path) => ({
          path,
          name: path === '/etf/:ticker' ? 'etf-detail' : undefined,
          component: { template: '<div />' },
        })),
      })
      guardPendingRating(router)
      await router.push('/etf/000000')
      savePendingRating({ ticker: '000000', choice: 'LIKE' })
      await router.push('/login?returnTo=%2Fetf%2F000000')
      await flushPromises()
      expect(peekPendingRatingTicker()).toBe('000000')

      await router.push('/')
      await flushPromises()
      expect(peekPendingRatingTicker()).toBeNull()

      await setup()
      expect(putEtfRating).not.toHaveBeenCalled()
      expect(fetchEtfRating).toHaveBeenCalled()
    })

    it('PUT이 실패하면 선택은 이미 지워졌으므로 다시 보내지 않는다', async () => {
      savePendingRating({ ticker: '000000', choice: 'LIKE' })
      vi.mocked(putEtfRating).mockRejectedValue(new ApiError(500, 'INTERNAL_ERROR', []))

      await setup()
      await flushPromises()

      expect(putEtfRating).toHaveBeenCalledTimes(1)
      expect(peekPendingRatingTicker()).toBeNull()
    })
  })

  it('상장폐지 ETF는 버튼도 결과도 없고 평가를 조회하지 않는다', async () => {
    const { wrapper: w } = await setup({ isDelisted: true })

    expect(fetchEtfRating).not.toHaveBeenCalled()
    expect(w.find('[data-area="rating"]').exists()).toBe(false)
    expect(w.find('[data-rating]').exists()).toBe(false)
    expect(w.text()).toBe('')
  })

  it('5명 이상이면 비율 문구, 5명 미만이면 인원 문구를 보여준다', async () => {
    const { wrapper: w } = await setup()
    expect(w.get('[data-testid="rating-summary"]').text()).toBe(
      '보유해 본 6명 중 67%가 좋게 평가했어요 (본인 응답 기준)',
    )
    w.unmount()

    vi.mocked(fetchEtfRating).mockResolvedValue(result({ totalCount: 3, likeCount: 3 }))
    const { wrapper: few } = await setup()
    expect(few.get('[data-testid="rating-summary"]').text()).toBe('아직 평가가 적어요 (3명)')
  })

  it('시연용 예시 평가가 들어 있으면 그 표시가 보이고, 없으면 보이지 않는다', async () => {
    vi.mocked(fetchEtfRating).mockResolvedValue(result({ demoIncluded: true }))
    const { wrapper: w } = await setup()
    expect(w.get('[data-testid="rating-demo"]').text()).toBe('시연용 예시 평가 포함')
    w.unmount()

    vi.mocked(fetchEtfRating).mockResolvedValue(result({ demoIncluded: false }))
    const { wrapper: plain } = await setup()
    expect(plain.find('[data-testid="rating-demo"]').exists()).toBe(false)
  })

  it('평가 조회가 실패하면 평가 영역에만 오류와 다시 시도를 보여주고, 다시 시도하면 결과가 보인다', async () => {
    vi.mocked(fetchEtfRating).mockRejectedValueOnce(new ApiError(500, 'INTERNAL_ERROR', []))
    const { wrapper: w } = await setup()
    expect(w.text()).toContain('평가를 불러오지 못했어요')
    expect(w.find('[data-rating]').exists()).toBe(false)

    await w
      .findAll('button')
      .find((b) => b.text() === '다시 시도')!
      .trigger('click')
    await flushPromises()

    expect(w.find('[data-testid="rating-summary"]').exists()).toBe(true)
  })

  it('같은 컴포넌트가 다른 종목으로 재사용되면 이전 종목에서 켠 보유 확인을 이어받지 않는다', async () => {
    const { wrapper: w } = await setup()
    await checkbox(w).setValue(true)
    expect(button(w, 'LIKE').element.disabled).toBe(false)

    await w.setProps({ ticker: '000001' })
    await flushPromises()

    expect(checkbox(w).element.checked).toBe(false)
    expect(button(w, 'LIKE').element.disabled).toBe(true)
  })

  it('받아 둔 두 종목의 내 평가가 모두 좋아요여도 종목을 오가면 새 종목의 평가대로 보유 확인을 켠다', async () => {
    vi.mocked(fetchEtfRating).mockResolvedValue(result({ myRating: 'LIKE' }))
    const { wrapper: w } = await setup()
    await w.setProps({ ticker: '000001' })
    await flushPromises()

    // 이미 받아 둔 종목으로 돌아와 내 평가가 같은 좋아요로 바로 보인다
    await w.setProps({ ticker: '000000' })
    await flushPromises()

    expect(checkbox(w).element.checked).toBe(true)
    expect(button(w, 'LIKE').attributes('aria-pressed')).toBe('true')
    expect(button(w, 'LIKE').element.disabled).toBe(false)
  })
})
