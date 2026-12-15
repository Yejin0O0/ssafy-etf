import { flushPromises, mount } from '@vue/test-utils'
import { onlineManager, QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, ref } from 'vue'

import { useAuthStore } from '@/features/auth'
import { ApiError, createAuthCanceledError, MemberAuthLostError, NetworkError } from '@/shared/api'
import { deleteInterestEtf, fetchInterestEtfs, putInterestEtf } from '../api/interestEtfApi'
import { interestEtfKeys } from '../api/interestEtfKeys'
import type { InterestEtfList } from '../types'
import { useInterestEtfToggle } from './useInterestEtfToggle'

vi.mock('../api/interestEtfApi', () => ({
  fetchInterestEtfs: vi.fn<typeof fetchInterestEtfs>(),
  putInterestEtf: vi.fn<typeof putInterestEtf>(),
  deleteInterestEtf: vi.fn<typeof deleteInterestEtf>(),
}))

const { mockToast } = vi.hoisted(() => ({ mockToast: { show: vi.fn<(msg: string) => number>() } }))
vi.mock('@/shared/composables/useToast', () => ({ useToast: () => mockToast }))

const TICKER = '000000'
const OTHER = '000001'

type Item = InterestEtfList['items'][number]
const item = (ticker: string, overrides: Partial<Item> = {}): Item => ({
  ticker,
  name: '테스트ETF',
  assetClass: null,
  region: null,
  yieldMultiple: null,
  shortTermCash: null,
  riskLevel: null,
  totalFee: null,
  netAssets: null,
  closePrice: null,
  changeRate: null,
  stale: false,
  delisted: false,
  addedAt: '2026-01-01T00:00:00+09:00',
  missingReasons: {},
  ...overrides,
})
const list = (...items: Item[]): InterestEtfList => ({ items, baseDate: '2026-01-02' })

function deferred<T = void>() {
  let resolve!: (value: T) => void
  let reject!: (error: unknown) => void
  const promise = new Promise<T>((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

async function setup({ loggedIn = true } = {}) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore()
  if (loggedIn) auth.setAccessToken('test-access')
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  const tickerRef = ref(TICKER)
  let toggle!: ReturnType<typeof useInterestEtfToggle>
  const wrapper = mount(
    defineComponent({
      setup() {
        toggle = useInterestEtfToggle(() => tickerRef.value)
        return () => null
      },
    }),
    { global: { plugins: [pinia, [VueQueryPlugin, { queryClient }]] } },
  )
  await flushPromises()
  /** 같은 앱에서 상세 화면을 새로 연다(뒤로가기 등으로 다시 마운트) */
  async function remount(symbol = TICKER) {
    let next!: ReturnType<typeof useInterestEtfToggle>
    mount(
      defineComponent({
        setup() {
          next = useInterestEtfToggle(() => symbol)
          return () => null
        },
      }),
      { global: { plugins: [pinia, [VueQueryPlugin, { queryClient }]] } },
    )
    await flushPromises()
    return next
  }
  return { toggle, auth, queryClient, wrapper, tickerRef, remount }
}

/** 보낸 요청을 순서대로 'PUT'·'DELETE'로 */
function sent() {
  const calls = [
    ...vi.mocked(putInterestEtf).mock.invocationCallOrder.map((order) => ({ order, kind: 'PUT' })),
    ...vi
      .mocked(deleteInterestEtf)
      .mock.invocationCallOrder.map((order) => ({ order, kind: 'DELETE' })),
  ]
  return calls.sort((a, b) => a.order - b.order).map((call) => call.kind)
}

describe('useInterestEtfToggle', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    vi.mocked(fetchInterestEtfs).mockResolvedValue(list())
    vi.mocked(putInterestEtf).mockResolvedValue()
    vi.mocked(deleteInterestEtf).mockResolvedValue()
  })

  describe('바로 바뀜', () => {
    it('빈 하트를 누르면 PUT 응답 전에 관심 등록 상태가 된다', async () => {
      const put = deferred()
      vi.mocked(putInterestEtf).mockReturnValue(put.promise)
      const { toggle } = await setup()
      expect(toggle.isInterested.value).toBe(false)

      toggle.toggle()

      expect(toggle.isInterested.value).toBe(true)
      await flushPromises()
      expect(putInterestEtf).toHaveBeenCalledWith(TICKER, expect.anything())
      put.resolve()
      await flushPromises()
      expect(toggle.isInterested.value).toBe(true)
    })

    it('관심 등록이 성공하면 하트는 응답대로 남고, 관심 목록 조회는 다음에 열 때 다시 읽는다', async () => {
      const { toggle, queryClient, auth } = await setup()

      toggle.toggle()
      await flushPromises()

      expect(toggle.isInterested.value).toBe(true)
      // 성공 직후 바로 다시 읽지는 않는다(옛 목록으로 하트가 깜빡이지 않게)
      expect(fetchInterestEtfs).toHaveBeenCalledTimes(1)
      const key = interestEtfKeys.list({ generation: auth.generation, isLoggedIn: true })
      expect(queryClient.getQueryState(key)?.isInvalidated).toBe(true)
    })

    it('관심 목록에 있는 종목은 채운 하트로 시작하고, 상장폐지여도 같다', async () => {
      vi.mocked(fetchInterestEtfs).mockResolvedValue(list(item(TICKER, { delisted: true })))
      const { toggle } = await setup()

      expect(toggle.isInterested.value).toBe(true)
      expect(toggle.canToggle.value).toBe(true)
    })

    it('관심 목록을 받기 전에는 누를 수 없고, 눌러도 보내지 않는다', async () => {
      vi.mocked(fetchInterestEtfs).mockReturnValue(new Promise(() => {}))
      const { toggle } = await setup()

      expect(toggle.canToggle.value).toBe(false)
      toggle.toggle()
      await flushPromises()
      expect(sent()).toEqual([])
      expect(toggle.isInterested.value).toBe(false)
    })

    it('처음 관심 목록 조회에 실패하면 누를 수 없다', async () => {
      vi.mocked(fetchInterestEtfs).mockRejectedValue(new ApiError(500, 'INTERNAL_ERROR', []))
      const { toggle } = await setup()

      expect(toggle.canToggle.value).toBe(false)
    })

    it('관심 목록을 다시 읽는 동안에는 누를 수 없다', async () => {
      const { toggle, queryClient, auth } = await setup()
      vi.mocked(fetchInterestEtfs).mockReturnValue(new Promise(() => {}))

      void queryClient.refetchQueries({
        queryKey: interestEtfKeys.list({ generation: auth.generation, isLoggedIn: true }),
      })
      await flushPromises()

      expect(toggle.canToggle.value).toBe(false)
      toggle.toggle()
      expect(toggle.isInterested.value).toBe(false)
    })

    it('관심 목록 다시 읽기가 연결을 기다리며 멈춘 동안에도 누를 수 없다', async () => {
      const { toggle, queryClient, auth } = await setup()
      onlineManager.setOnline(false)
      try {
        void queryClient.refetchQueries({
          queryKey: interestEtfKeys.list({ generation: auth.generation, isLoggedIn: true }),
        })
        await flushPromises()

        expect(toggle.canToggle.value).toBe(false)
        toggle.toggle()
        expect(toggle.isInterested.value).toBe(false)
      } finally {
        onlineManager.setOnline(true)
      }
    })

    it('등록한 뒤 화면을 떠났다가 다시 열 때 받은 목록에 없으면(다른 탭에서 해제) 빈 하트다', async () => {
      const { toggle, wrapper, remount } = await setup()
      toggle.toggle()
      await flushPromises()
      expect(toggle.isInterested.value).toBe(true)
      wrapper.unmount()

      vi.mocked(fetchInterestEtfs).mockResolvedValue(list())
      const reopened = await remount()

      expect(fetchInterestEtfs).toHaveBeenCalledTimes(2)
      expect(reopened.isInterested.value).toBe(false)
    })

    it('다시 열 때 받은 목록이 앞 목록과 같은 밀리초에 와도 목록에 없으면 빈 하트다', async () => {
      const now = vi.spyOn(Date, 'now').mockReturnValue(1_700_000_000_000)
      try {
        const { toggle, wrapper, remount } = await setup()
        toggle.toggle()
        await flushPromises()
        wrapper.unmount()

        vi.mocked(fetchInterestEtfs).mockResolvedValue(list())
        const reopened = await remount()

        expect(fetchInterestEtfs).toHaveBeenCalledTimes(2)
        expect(reopened.isInterested.value).toBe(false)
      } finally {
        now.mockRestore()
      }
    })

    it('같은 화면에서 다른 종목을 보고 돌아와도 등록한 상태가 남는다', async () => {
      const { toggle, tickerRef } = await setup()

      toggle.toggle()
      await flushPromises()
      tickerRef.value = OTHER
      await flushPromises()
      expect(toggle.isInterested.value).toBe(false)
      tickerRef.value = TICKER
      await flushPromises()

      expect(toggle.isInterested.value).toBe(true)
    })

    it('요청 중에 시작한 관심 목록 조회가 옛 목록으로 늦게 와도 등록한 하트를 덮지 않는다', async () => {
      const put = deferred()
      vi.mocked(putInterestEtf).mockReturnValue(put.promise)
      const { toggle, queryClient, auth } = await setup()
      toggle.toggle()
      await flushPromises()
      // 요청 중에 창으로 돌아와 목록 다시 읽기가 시작됐고, 서버는 반영 전 목록을 돌려준다
      const stale = deferred<InterestEtfList>()
      vi.mocked(fetchInterestEtfs).mockReturnValue(stale.promise)
      void queryClient.refetchQueries({
        queryKey: interestEtfKeys.list({ generation: auth.generation, isLoggedIn: true }),
      })
      await flushPromises()

      put.resolve()
      await flushPromises()
      stale.resolve(list())
      await flushPromises()

      expect(toggle.isInterested.value).toBe(true)
    })

    it('거절(5xx)이면 원래 하트로 돌아가고 안내한 뒤 관심 목록을 다시 읽는다', async () => {
      vi.mocked(putInterestEtf).mockRejectedValue(new ApiError(500, 'INTERNAL_ERROR', []))
      const { toggle } = await setup()

      toggle.toggle()
      await flushPromises()

      expect(toggle.isInterested.value).toBe(false)
      expect(mockToast.show).toHaveBeenCalledWith('잠시 후 다시 시도해주세요.')
      expect(fetchInterestEtfs).toHaveBeenCalledTimes(2)
    })

    it('거절(404)도 원래 하트로 돌아가고 관심 목록을 다시 읽는다', async () => {
      vi.mocked(fetchInterestEtfs).mockResolvedValue(list(item(TICKER)))
      vi.mocked(deleteInterestEtf).mockRejectedValue(new ApiError(404, 'ETF_NOT_FOUND', []))
      const { toggle } = await setup()

      toggle.toggle()
      await flushPromises()

      expect(toggle.isInterested.value).toBe(true)
      expect(mockToast.show).toHaveBeenCalled()
      expect(fetchInterestEtfs).toHaveBeenCalledTimes(2)
    })

    it('시간 초과·끊김이면 관심 목록을 다시 읽어 서버 상태대로 그린다', async () => {
      vi.mocked(putInterestEtf).mockRejectedValue(new NetworkError('timeout'))
      const { toggle } = await setup()
      // 서버는 실제로 받았다
      vi.mocked(fetchInterestEtfs).mockResolvedValue(list(item(TICKER)))

      toggle.toggle()
      await flushPromises()

      expect(mockToast.show).toHaveBeenCalled()
      expect(toggle.isInterested.value).toBe(true)
    })

    it('다시 읽기도 실패하면 마지막으로 받은 목록으로 다시 누를 수 있다', async () => {
      vi.mocked(putInterestEtf).mockRejectedValue(new NetworkError('offline'))
      const { toggle } = await setup()
      vi.mocked(fetchInterestEtfs).mockRejectedValue(new NetworkError('offline'))

      toggle.toggle()
      await flushPromises()

      expect(toggle.isInterested.value).toBe(false)
      expect(toggle.canToggle.value).toBe(true)
    })

    it('요청이 취소되면 안내 없이 관심 목록을 다시 읽어 서버 상태대로 그린다', async () => {
      vi.mocked(putInterestEtf).mockRejectedValue(createAuthCanceledError())
      const { toggle } = await setup()
      vi.mocked(fetchInterestEtfs).mockResolvedValue(list(item(TICKER)))

      toggle.toggle()
      await flushPromises()

      expect(mockToast.show).not.toHaveBeenCalled()
      expect(fetchInterestEtfs).toHaveBeenCalledTimes(2)
      expect(toggle.isInterested.value).toBe(true)
    })

    it('해제가 성공한 뒤 이어 보낸 등록이 거절되고 다시 읽기도 실패하면, 해제 전 목록이 아니라 성공한 해제대로 빈 하트다', async () => {
      vi.mocked(fetchInterestEtfs).mockResolvedValue(list(item(TICKER)))
      const del = deferred()
      vi.mocked(deleteInterestEtf).mockReturnValue(del.promise)
      vi.mocked(putInterestEtf).mockRejectedValue(
        new ApiError(409, 'INTEREST_ETF_LIMIT_EXCEEDED', []),
      )
      const { toggle } = await setup()
      expect(toggle.isInterested.value).toBe(true)

      toggle.toggle()
      await flushPromises()
      toggle.toggle()
      vi.mocked(fetchInterestEtfs).mockRejectedValue(new NetworkError('offline'))
      del.resolve()
      await flushPromises()

      expect(sent()).toEqual(['DELETE', 'PUT'])
      expect(toggle.isInterested.value).toBe(false)
    })

    it('실패하면 기다리던 다음 상태는 보내지 않는다', async () => {
      const put = deferred()
      vi.mocked(putInterestEtf).mockReturnValue(put.promise)
      const { toggle } = await setup()

      toggle.toggle()
      toggle.toggle()
      put.reject(new ApiError(500, 'INTERNAL_ERROR', []))
      await flushPromises()

      expect(sent()).toEqual(['PUT'])
      expect(toggle.isInterested.value).toBe(false)
    })
  })

  describe('31번째 관심 등록', () => {
    it('409 INTEREST_ETF_LIMIT_EXCEEDED면 빈 하트로 돌아가고 30개 안내가 뜬다', async () => {
      vi.mocked(putInterestEtf).mockRejectedValue(
        new ApiError(409, 'INTEREST_ETF_LIMIT_EXCEEDED', []),
      )
      const { toggle } = await setup()

      toggle.toggle()
      await flushPromises()

      expect(toggle.isInterested.value).toBe(false)
      expect(mockToast.show).toHaveBeenCalledWith('관심 ETF는 30개까지 담을 수 있어요')
    })
  })

  describe('연타', () => {
    it('요청 중 등록→해제를 누르면 PUT이 끝난 뒤 DELETE를 보내 빈 하트로 끝난다', async () => {
      const put = deferred()
      vi.mocked(putInterestEtf).mockReturnValue(put.promise)
      const { toggle } = await setup()

      toggle.toggle()
      toggle.toggle()
      expect(toggle.isInterested.value).toBe(false)
      await flushPromises()
      expect(sent()).toEqual(['PUT'])

      put.resolve()
      await flushPromises()

      expect(sent()).toEqual(['PUT', 'DELETE'])
      expect(toggle.isInterested.value).toBe(false)
    })

    it('요청 중 등록→해제→등록이면 PUT 하나만 보낸다', async () => {
      const put = deferred()
      vi.mocked(putInterestEtf).mockReturnValue(put.promise)
      const { toggle } = await setup()

      toggle.toggle()
      toggle.toggle()
      toggle.toggle()
      put.resolve()
      await flushPromises()

      expect(sent()).toEqual(['PUT'])
      expect(toggle.isInterested.value).toBe(true)
    })

    it('요청 중 종목이 바뀌면 이전 요청 결과를 새 종목 하트에 쓰지 않는다', async () => {
      const put = deferred()
      vi.mocked(putInterestEtf).mockReturnValue(put.promise)
      const { toggle, tickerRef } = await setup()

      toggle.toggle()
      await flushPromises()
      tickerRef.value = OTHER
      await flushPromises()
      put.resolve()
      await flushPromises()

      expect(toggle.isInterested.value).toBe(false)
      expect(sent()).toEqual(['PUT'])
    })

    it('A의 PUT이 진행 중일 때 A→B→A로 돌아오면 A는 마지막 선택대로 보이고, 다시 누른 해제는 PUT이 끝난 뒤에 보낸다', async () => {
      const put = deferred()
      vi.mocked(putInterestEtf).mockReturnValue(put.promise)
      const { toggle, tickerRef } = await setup()

      toggle.toggle()
      await flushPromises()
      tickerRef.value = OTHER
      await flushPromises()
      tickerRef.value = TICKER
      await flushPromises()
      expect(toggle.isInterested.value).toBe(true)

      toggle.toggle()
      await flushPromises()
      expect(toggle.isInterested.value).toBe(false)
      expect(sent()).toEqual(['PUT'])

      put.resolve()
      await flushPromises()
      expect(sent()).toEqual(['PUT', 'DELETE'])
      expect(toggle.isInterested.value).toBe(false)
    })

    it('A→B→A 뒤 해제→등록을 눌러도 A의 요청은 한 번에 하나씩 가서, 응답 순서가 뒤바뀌지 않고 마지막 선택으로 끝난다', async () => {
      const first = deferred()
      const second = deferred()
      vi.mocked(putInterestEtf).mockReturnValueOnce(first.promise)
      vi.mocked(deleteInterestEtf).mockReturnValueOnce(second.promise)
      const { toggle, tickerRef } = await setup()

      toggle.toggle()
      await flushPromises()
      tickerRef.value = OTHER
      await flushPromises()
      tickerRef.value = TICKER
      await flushPromises()
      toggle.toggle()
      toggle.toggle()
      toggle.toggle()
      await flushPromises()
      // 첫 PUT이 끝나기 전에는 아무것도 더 보내지 않는다
      expect(sent()).toEqual(['PUT'])

      first.resolve()
      await flushPromises()
      expect(sent()).toEqual(['PUT', 'DELETE'])
      second.resolve()
      await flushPromises()

      expect(sent()).toEqual(['PUT', 'DELETE'])
      expect(toggle.isInterested.value).toBe(false)
    })

    it('A의 PUT이 진행 중일 때 화면을 떠났다가 A 상세를 다시 열어도 마지막 선택대로 보이고, 누른 해제는 PUT이 끝난 뒤에 보낸다', async () => {
      const put = deferred()
      vi.mocked(putInterestEtf).mockReturnValue(put.promise)
      const { toggle, wrapper, remount } = await setup()

      toggle.toggle()
      await flushPromises()
      wrapper.unmount()
      const reopened = await remount()
      expect(reopened.isInterested.value).toBe(true)

      reopened.toggle()
      await flushPromises()
      expect(sent()).toEqual(['PUT'])

      put.resolve()
      await flushPromises()
      expect(sent()).toEqual(['PUT', 'DELETE'])
      expect(reopened.isInterested.value).toBe(false)
    })

    it('다른 종목으로 옮긴 뒤 앞 요청이 실패하면 보고 있는 화면의 관심 목록을 다시 읽는다', async () => {
      const put = deferred()
      vi.mocked(putInterestEtf).mockReturnValue(put.promise)
      const { toggle, tickerRef } = await setup()

      toggle.toggle()
      await flushPromises()
      tickerRef.value = OTHER
      await flushPromises()
      // 시간 초과였지만 서버는 받았다
      vi.mocked(fetchInterestEtfs).mockResolvedValue(list(item(TICKER)))
      put.reject(new NetworkError('timeout'))
      await flushPromises()
      tickerRef.value = TICKER
      await flushPromises()

      expect(fetchInterestEtfs).toHaveBeenCalledTimes(2)
      expect(toggle.isInterested.value).toBe(true)
    })

    it('요청 중 로그인 상태가 바뀌면 이전 요청 결과를 쓰지 않는다', async () => {
      const put = deferred()
      vi.mocked(putInterestEtf).mockReturnValue(put.promise)
      const { toggle, auth } = await setup()

      toggle.toggle()
      await flushPromises()
      auth.setAccessToken('other-access')
      await flushPromises()
      put.reject(new ApiError(500, 'INTERNAL_ERROR', []))
      await flushPromises()

      expect(mockToast.show).not.toHaveBeenCalled()
      expect(toggle.isInterested.value).toBe(false)
    })
  })

  describe('비회원', () => {
    it('비회원이면 관심 목록을 조회하지 않고 빈 하트다', async () => {
      const { toggle } = await setup({ loggedIn: false })

      expect(fetchInterestEtfs).not.toHaveBeenCalled()
      expect(toggle.isInterested.value).toBe(false)
      expect(toggle.canToggle.value).toBe(true)
    })

    it('비회원이 누르면 요청 없이 로그인 안내를 요청한다', async () => {
      const { toggle } = await setup({ loggedIn: false })

      toggle.toggle()
      await flushPromises()

      expect(sent()).toEqual([])
      expect(toggle.needsLogin.value).toBe(true)
      expect(toggle.isInterested.value).toBe(false)
    })

    it('로그인하면 그 계정 관심 목록대로 그리고 관심 등록을 보내지 않는다', async () => {
      const { toggle, auth } = await setup({ loggedIn: false })
      toggle.toggle()
      vi.mocked(fetchInterestEtfs).mockResolvedValue(list())

      auth.setAccessToken('test-access')
      await flushPromises()

      expect(fetchInterestEtfs).toHaveBeenCalledTimes(1)
      expect(toggle.isInterested.value).toBe(false)
      expect(sent()).toEqual([])
    })

    it('로그인 복원 중에 누르면 복원이 끝날 때까지 안내를 미루고, 끝난 뒤에도 비회원일 때만 띄운다', async () => {
      const { toggle, auth } = await setup({ loggedIn: false })
      const restoring = deferred()
      vi.spyOn(auth, 'whenRestored').mockReturnValue(restoring.promise)

      toggle.toggle()
      await flushPromises()
      expect(toggle.needsLogin.value).toBe(false)

      restoring.resolve()
      await flushPromises()
      expect(toggle.needsLogin.value).toBe(true)
      expect(sent()).toEqual([])
    })

    it('요청 중 다른 계정으로 바뀌어 로그인 확인에 실패해도 새 회원에게 로그인 안내를 띄우지 않는다', async () => {
      const put = deferred()
      vi.mocked(putInterestEtf).mockReturnValue(put.promise)
      const { toggle, auth } = await setup()

      toggle.toggle()
      await flushPromises()
      auth.setAccessToken('other-access')
      put.reject(new MemberAuthLostError())
      await flushPromises()

      expect(toggle.needsLogin.value).toBe(false)
    })

    it('보낼 때 로그인이 지워졌으면 다시 보내지 않고 로그인 안내를 요청한다', async () => {
      vi.mocked(putInterestEtf).mockRejectedValue(new MemberAuthLostError())
      const { toggle } = await setup()

      toggle.toggle()
      await flushPromises()

      expect(sent()).toEqual(['PUT'])
      expect(toggle.needsLogin.value).toBe(true)
      expect(toggle.isInterested.value).toBe(false)
      expect(mockToast.show).not.toHaveBeenCalled()
    })
  })

  describe('스냅샷', () => {
    it('관심 등록해도 ETF 목록과 AI 추천 카드 조회를 다시 읽게 하지 않는다', async () => {
      const { toggle, queryClient } = await setup()
      const listKey = ['etf', 'list', 'snapshot']
      const cardKey = ['recommendation', 'aiCard', 'snapshot']
      queryClient.setQueryData(listKey, { kept: true })
      queryClient.setQueryData(cardKey, { kept: true })

      toggle.toggle()
      await flushPromises()

      expect(queryClient.getQueryState(listKey)?.isInvalidated).toBe(false)
      expect(queryClient.getQueryState(cardKey)?.isInvalidated).toBe(false)
    })
  })
})
