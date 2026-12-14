import { flushPromises, mount } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, ref } from 'vue'

import { useAuthStore } from '@/features/auth'
import { ApiError, MemberAuthLostError, NetworkError } from '@/shared/api'
import { fetchEtfRating, putEtfRating } from '../api/evaluationApi'
import type { EtfRatingResult } from '../types'
import { useEtfRatingSync } from './useEtfRatingSync'

vi.mock('../api/evaluationApi', () => ({
  fetchEtfRating: vi.fn<typeof fetchEtfRating>(),
  putEtfRating: vi.fn<typeof putEtfRating>(),
}))

const { mockToast } = vi.hoisted(() => ({ mockToast: { show: vi.fn<(msg: string) => number>() } }))
vi.mock('@/shared/composables/useToast', () => ({ useToast: () => mockToast }))

const TICKER = '000000'

const result = (myRating: EtfRatingResult['myRating'], overrides = {}): EtfRatingResult => ({
  totalCount: 6,
  likeCount: 4,
  demoIncluded: false,
  myRating,
  ...overrides,
})

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (error: unknown) => void
  const promise = new Promise<T>((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

async function setup({ loggedIn = true, enabled = true } = {}) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore()
  if (loggedIn) auth.setAccessToken('test-access')
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  const tickerRef = ref(TICKER)
  let sync!: ReturnType<typeof useEtfRatingSync>
  const wrapper = mount(
    defineComponent({
      setup() {
        sync = useEtfRatingSync(() => tickerRef.value, { enabled: () => enabled })
        return () => null
      },
    }),
    { global: { plugins: [pinia, [VueQueryPlugin, { queryClient }]] } },
  )
  await flushPromises()
  return { sync, auth, queryClient, wrapper, tickerRef }
}

const putArgs = () => vi.mocked(putEtfRating).mock.calls.map(([, choice]) => choice)

describe('useEtfRatingSync', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    vi.mocked(fetchEtfRating).mockResolvedValue(result(null))
  })

  it('평가가 없을 때 좋아요를 누르면 LIKE를 보내고, 응답이 오기 전에도 좋아요로 보인다', async () => {
    const put = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValue(put.promise)
    const { sync } = await setup()
    expect(sync.myRating.value).toBeNull()

    sync.select('LIKE')
    await flushPromises()

    expect(putEtfRating).toHaveBeenCalledWith(TICKER, 'LIKE', expect.anything())
    expect(sync.myRating.value).toBe('LIKE')
    put.resolve(result('LIKE', { totalCount: 7, likeCount: 5 }))
    await flushPromises()
    expect(sync.myRating.value).toBe('LIKE')
    expect(sync.result.value?.totalCount).toBe(7)
  })

  it('이어서 반영(apply)은 누른 버튼 그대로의 최종 상태를 한 번 보내고, 응답이 오면 화면은 그 상태다', async () => {
    vi.mocked(putEtfRating).mockResolvedValue(result('LIKE', { totalCount: 7, likeCount: 5 }))
    const { sync } = await setup()

    sync.apply('LIKE')
    await flushPromises()

    expect(putArgs()).toEqual(['LIKE'])
    expect(sync.myRating.value).toBe('LIKE')
    expect(sync.result.value?.totalCount).toBe(7)
  })

  it('이어서 반영(apply)은 이미 같은 평가가 있어도 취소하지 않는다(재클릭 규칙을 쓰지 않는다)', async () => {
    vi.mocked(fetchEtfRating).mockResolvedValue(result('LIKE'))
    const { sync } = await setup()

    sync.apply('LIKE')
    await flushPromises()

    expect(putEtfRating).not.toHaveBeenCalled()
    expect(sync.myRating.value).toBe('LIKE')
  })

  it('이어서 반영(apply)은 비회원이거나 평가 조회 전이면 보내지 않는다', async () => {
    const { sync } = await setup({ loggedIn: false })

    sync.apply('LIKE')
    await flushPromises()

    expect(putEtfRating).not.toHaveBeenCalled()
  })

  it('같은 버튼을 다시 누르면 NONE을 보내 취소하고, 응답 뒤 내 평가가 없다', async () => {
    vi.mocked(fetchEtfRating).mockResolvedValue(result('LIKE'))
    vi.mocked(putEtfRating).mockResolvedValue(result(null, { totalCount: 5, likeCount: 3 }))
    const { sync } = await setup()

    sync.select('LIKE')
    await flushPromises()

    expect(putArgs()).toEqual(['NONE'])
    expect(sync.myRating.value).toBeNull()
    expect(sync.result.value?.totalCount).toBe(5)
  })

  it('반대 버튼을 누르면 그 상태를 보낸다', async () => {
    vi.mocked(fetchEtfRating).mockResolvedValue(result('LIKE'))
    vi.mocked(putEtfRating).mockResolvedValue(result('DISLIKE'))
    const { sync } = await setup()

    sync.select('DISLIKE')
    await flushPromises()

    expect(putArgs()).toEqual(['DISLIKE'])
    expect(sync.myRating.value).toBe('DISLIKE')
  })

  it('요청 중에 연달아 눌러도 앞 요청이 끝난 뒤 마지막 희망 상태만 한 번 더 보내고, 화면은 마지막 응답이다', async () => {
    const first = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(first.promise)
    vi.mocked(putEtfRating).mockResolvedValueOnce(
      result('DISLIKE', { totalCount: 9, likeCount: 4 }),
    )
    const { sync } = await setup()

    sync.select('LIKE') // LIKE를 보낸다
    sync.select('DISLIKE') // 희망: DISLIKE
    sync.select('LIKE') // 희망: LIKE
    sync.select('DISLIKE') // 희망: DISLIKE. 마지막만 남는다
    await flushPromises()
    expect(putArgs()).toEqual(['LIKE'])
    expect(sync.myRating.value).toBe('DISLIKE')

    first.resolve(result('LIKE'))
    await flushPromises()

    expect(putArgs()).toEqual(['LIKE', 'DISLIKE'])
    expect(sync.myRating.value).toBe('DISLIKE')
    expect(sync.result.value?.totalCount).toBe(9)
    expect(fetchEtfRating).toHaveBeenCalledTimes(1)
  })

  it('요청 중에 눌러 마지막 희망이 이미 서버에 반영된 상태와 같아지면 더 보내지 않는다', async () => {
    const first = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(first.promise)
    const { sync } = await setup()

    sync.select('LIKE')
    sync.select('LIKE') // 희망: NONE
    sync.select('LIKE') // 희망: LIKE
    first.resolve(result('LIKE'))
    await flushPromises()

    expect(putArgs()).toEqual(['LIKE'])
    expect(sync.myRating.value).toBe('LIKE')
  })

  it('4xx·5xx 응답이면 알리고 GET으로 서버 상태에 다시 맞추며, 기다리던 희망 상태는 보내지 않는다', async () => {
    const first = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(first.promise)
    vi.mocked(fetchEtfRating).mockResolvedValueOnce(result('DISLIKE'))
    vi.mocked(fetchEtfRating).mockResolvedValueOnce(result('DISLIKE', { totalCount: 8 }))
    const { sync } = await setup()
    expect(sync.myRating.value).toBe('DISLIKE')

    sync.select('DISLIKE') // NONE을 보낸다
    sync.select('LIKE') // 기다리는 희망: LIKE
    first.reject(new ApiError(500, 'INTERNAL_ERROR', []))
    await flushPromises()

    expect(putArgs()).toEqual(['NONE'])
    expect(fetchEtfRating).toHaveBeenCalledTimes(2)
    expect(sync.myRating.value).toBe('DISLIKE')
    expect(sync.result.value?.totalCount).toBe(8)
    expect(mockToast.show).toHaveBeenCalledTimes(1)
  })

  it('상장폐지 ETF 거절(409 ETF_DELISTED)도 서버 상태에 다시 맞추고 그 안내를 보여준다', async () => {
    vi.mocked(putEtfRating).mockRejectedValue(new ApiError(409, 'ETF_DELISTED', []))
    const { sync } = await setup()

    sync.select('LIKE')
    await flushPromises()

    expect(fetchEtfRating).toHaveBeenCalledTimes(2)
    expect(sync.myRating.value).toBeNull()
    expect(mockToast.show).toHaveBeenCalledWith('상장폐지된 ETF는 평가할 수 없어요')
  })

  it('시간 초과면 GET으로 읽지 않고 같은 최종 상태 PUT을 한 번만 다시 보내 그 응답을 쓴다', async () => {
    vi.mocked(putEtfRating).mockRejectedValueOnce(new NetworkError('timeout'))
    vi.mocked(putEtfRating).mockResolvedValueOnce(result('LIKE', { totalCount: 7, likeCount: 5 }))
    const { sync } = await setup()

    sync.select('LIKE')
    await flushPromises()

    expect(putArgs()).toEqual(['LIKE', 'LIKE'])
    expect(fetchEtfRating).toHaveBeenCalledTimes(1)
    expect(sync.myRating.value).toBe('LIKE')
    expect(sync.result.value?.totalCount).toBe(7)
    expect(mockToast.show).not.toHaveBeenCalled()
  })

  it('시간 초과 뒤 다시 보낼 때는 그사이 바뀐 최종 희망 상태를 보낸다', async () => {
    const first = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(first.promise)
    vi.mocked(putEtfRating).mockResolvedValueOnce(result('DISLIKE'))
    const { sync } = await setup()

    sync.select('LIKE')
    sync.select('DISLIKE')
    first.reject(new NetworkError('timeout'))
    await flushPromises()

    expect(putArgs()).toEqual(['LIKE', 'DISLIKE'])
    expect(sync.myRating.value).toBe('DISLIKE')
  })

  it('다시 보내도 불확실하면 한 번만 다시 보내고 안내한 뒤, 버튼은 마지막으로 확인된 서버 상태로 둔다', async () => {
    vi.mocked(fetchEtfRating).mockResolvedValue(result('DISLIKE'))
    vi.mocked(putEtfRating).mockRejectedValue(new NetworkError('timeout'))
    const { sync } = await setup()

    sync.select('LIKE')
    await flushPromises()

    expect(putEtfRating).toHaveBeenCalledTimes(2)
    expect(putArgs()).toEqual(['LIKE', 'LIKE'])
    expect(fetchEtfRating).toHaveBeenCalledTimes(1)
    expect(sync.myRating.value).toBe('DISLIKE')
    expect(mockToast.show).toHaveBeenCalledWith(
      '응답이 늦어지고 있어요. 잠시 후 다시 시도해주세요.',
    )
  })

  it('다시 보낸 요청이 거절되면(4xx·5xx) GET으로 서버 상태에 맞춘다', async () => {
    vi.mocked(putEtfRating).mockRejectedValueOnce(new NetworkError('offline'))
    vi.mocked(putEtfRating).mockRejectedValueOnce(new ApiError(500, 'INTERNAL_ERROR', []))
    vi.mocked(fetchEtfRating).mockResolvedValueOnce(result(null))
    vi.mocked(fetchEtfRating).mockResolvedValueOnce(result('LIKE'))
    const { sync } = await setup()

    sync.select('LIKE')
    await flushPromises()

    expect(putEtfRating).toHaveBeenCalledTimes(2)
    expect(fetchEtfRating).toHaveBeenCalledTimes(2)
    expect(sync.myRating.value).toBe('LIKE')
  })

  it('로그인이 지워져 보내지 못하면 다시 보내지 않고 로그인 안내를 요청하며 서버 상태로 둔다', async () => {
    vi.mocked(fetchEtfRating).mockResolvedValue(result('DISLIKE'))
    vi.mocked(putEtfRating).mockRejectedValue(new MemberAuthLostError())
    const { sync } = await setup()

    sync.select('LIKE')
    await flushPromises()

    expect(putEtfRating).toHaveBeenCalledTimes(1)
    expect(sync.needsLogin.value).toBe(true)
    expect(sync.myRating.value).toBe('DISLIKE')
    expect(mockToast.show).not.toHaveBeenCalled()
  })

  it('비회원이 누르면 보내지 않고 로그인 안내를 요청한다', async () => {
    const { sync } = await setup({ loggedIn: false })

    sync.select('LIKE')
    await flushPromises()

    expect(putEtfRating).not.toHaveBeenCalled()
    expect(sync.needsLogin.value).toBe(true)
    expect(sync.myRating.value).toBeNull()
  })

  it('요청은 화면이 회원으로 확인한 인증 세대를 실어 보낸다', async () => {
    vi.mocked(putEtfRating).mockResolvedValue(result('LIKE'))
    const { sync, auth } = await setup()

    sync.select('LIKE')
    await flushPromises()

    expect(putEtfRating).toHaveBeenCalledWith(TICKER, 'LIKE', {
      memberAuthGeneration: auth.generation,
    })
  })

  it('로그아웃하면 이전 회원의 내 평가가 비회원 화면에 남지 않고 새 조회가 끝나야 보인다', async () => {
    const guestFetch = deferred<EtfRatingResult>()
    vi.mocked(fetchEtfRating).mockResolvedValueOnce(result('LIKE'))
    vi.mocked(fetchEtfRating).mockReturnValueOnce(guestFetch.promise)
    const { sync, auth } = await setup()
    expect(sync.myRating.value).toBe('LIKE')

    auth.logout()
    await flushPromises()

    expect(sync.myRating.value).toBeNull()
    expect(sync.isPending.value).toBe(true)
    guestFetch.resolve(result(null))
    await flushPromises()
    expect(sync.myRating.value).toBeNull()
    expect(sync.isPending.value).toBe(false)
  })

  it('다른 회원으로 로그인하면 이전 회원의 내 평가를 재사용하지 않고 새 회원의 평가를 받는다', async () => {
    vi.mocked(fetchEtfRating).mockResolvedValueOnce(result('LIKE'))
    vi.mocked(fetchEtfRating).mockResolvedValueOnce(result('DISLIKE'))
    const { sync, auth } = await setup()
    expect(sync.myRating.value).toBe('LIKE')

    auth.logout()
    auth.setAccessToken('other-access')
    await flushPromises()

    expect(fetchEtfRating).toHaveBeenCalledTimes(2)
    expect(sync.myRating.value).toBe('DISLIKE')
  })

  it('요청 중에 로그아웃해도 그 응답이 비회원 화면의 평가 결과를 바꾸지 않고, 기다리던 희망 상태도 보내지 않는다', async () => {
    const first = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(first.promise)
    vi.mocked(fetchEtfRating).mockResolvedValueOnce(result(null))
    vi.mocked(fetchEtfRating).mockResolvedValueOnce(result(null))
    const { sync, auth } = await setup()

    sync.select('LIKE')
    sync.select('DISLIKE')
    auth.logout()
    await flushPromises()
    first.resolve(result('LIKE'))
    await flushPromises()

    expect(putArgs()).toEqual(['LIKE'])
    expect(sync.myRating.value).toBeNull()
  })

  it('enabled가 false면 평가 결과를 조회하지 않는다', async () => {
    const { sync } = await setup({ enabled: false })

    expect(fetchEtfRating).not.toHaveBeenCalled()
    expect(sync.result.value).toBeUndefined()
  })

  it('요청이 나가 있는 동안 로그인 상태가 바뀌어도 새 로그인 상태에서 누른 평가는 서버로 간다', async () => {
    const stale = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(stale.promise)
    vi.mocked(putEtfRating).mockResolvedValueOnce(result('DISLIKE', { totalCount: 8 }))
    const { sync, auth } = await setup()

    sync.select('LIKE') // 이 요청은 응답이 오지 않은 채 남는다
    auth.logout()
    auth.setAccessToken('other-access')
    await flushPromises()
    sync.select('DISLIKE')
    await flushPromises()

    expect(putArgs()).toEqual(['LIKE', 'DISLIKE'])
    expect(putEtfRating).toHaveBeenLastCalledWith(TICKER, 'DISLIKE', {
      memberAuthGeneration: auth.generation,
    })
    expect(sync.myRating.value).toBe('DISLIKE')

    // 이전 로그인 상태의 응답이 늦게 와도 새 화면을 바꾸지 않는다
    stale.resolve(result('LIKE', { totalCount: 99 }))
    await flushPromises()
    expect(sync.myRating.value).toBe('DISLIKE')
    expect(sync.result.value?.totalCount).toBe(8)
  })

  it('요청이 나가 있는 동안 종목이 바뀌어도 새 종목에서 누른 평가는 그 종목으로 간다', async () => {
    const stale = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(stale.promise)
    vi.mocked(putEtfRating).mockResolvedValueOnce(result('LIKE'))
    const { sync, tickerRef } = await setup()

    sync.select('LIKE')
    tickerRef.value = '000001'
    await flushPromises()
    expect(sync.myRating.value).toBeNull()
    sync.select('LIKE')
    await flushPromises()

    expect(vi.mocked(putEtfRating).mock.calls.map(([t, c]) => [t, c])).toEqual([
      [TICKER, 'LIKE'],
      ['000001', 'LIKE'],
    ])
    expect(sync.myRating.value).toBe('LIKE')
  })

  it('A 요청이 나가 있는 동안 B로 옮겨 평가한 뒤 A가 시간 초과로 끝나도 B의 선택을 A로 다시 보내지 않는다', async () => {
    const stale = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(stale.promise)
    vi.mocked(putEtfRating).mockResolvedValueOnce(result('DISLIKE'))
    const { sync, tickerRef } = await setup()

    sync.select('LIKE') // A 요청은 응답이 오지 않은 채 남는다
    tickerRef.value = '000001'
    await flushPromises()
    sync.select('DISLIKE')
    await flushPromises()
    stale.reject(new NetworkError('timeout'))
    await flushPromises()

    expect(vi.mocked(putEtfRating).mock.calls.map(([t, c]) => [t, c])).toEqual([
      [TICKER, 'LIKE'],
      ['000001', 'DISLIKE'],
    ])
    expect(sync.myRating.value).toBe('DISLIKE')
  })

  it('요청이 나가 있는 동안 로그인 상태가 바뀐 뒤 그 요청이 시간 초과로 끝나도 새 로그인 상태의 선택을 이전 요청으로 다시 보내지 않는다', async () => {
    const stale = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(stale.promise)
    vi.mocked(putEtfRating).mockResolvedValueOnce(result('DISLIKE'))
    const { sync, auth } = await setup()
    const oldGeneration = auth.generation

    sync.select('LIKE')
    auth.logout()
    auth.setAccessToken('other-access')
    await flushPromises()
    sync.select('DISLIKE')
    await flushPromises()
    stale.reject(new NetworkError('timeout'))
    await flushPromises()

    expect(putArgs()).toEqual(['LIKE', 'DISLIKE'])
    expect(putEtfRating).not.toHaveBeenCalledWith(TICKER, 'DISLIKE', {
      memberAuthGeneration: oldGeneration,
    })
    expect(sync.myRating.value).toBe('DISLIKE')
  })

  it('요청이 나가 있는 동안 평가 영역이 사라진 뒤 그 요청이 시간 초과로 끝나도 다시 보내지 않는다', async () => {
    const stale = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(stale.promise)
    const { sync, wrapper } = await setup()

    sync.select('LIKE')
    wrapper.unmount() // 다른 화면으로 떠나 평가 영역이 없어진다
    stale.reject(new NetworkError('timeout'))
    await flushPromises()

    expect(putArgs()).toEqual(['LIKE'])
  })

  it('요청이 나가 있는 동안 다른 종목에 갔다가 돌아온 뒤 그 요청이 성공하면 돌아온 화면도 서버 상태로 맞춘다', async () => {
    const put = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(put.promise)
    const { sync, tickerRef } = await setup()

    sync.select('LIKE')
    tickerRef.value = '000001'
    await flushPromises()
    tickerRef.value = TICKER // PUT이 끝나기 전에 같은 종목으로 돌아와 평가 없음을 다시 받는다
    await flushPromises()
    expect(sync.myRating.value).toBeNull()

    vi.mocked(fetchEtfRating).mockResolvedValue(result('LIKE', { totalCount: 7 }))
    put.resolve(result('LIKE', { totalCount: 7 }))
    await flushPromises()

    expect(sync.myRating.value).toBe('LIKE')
    expect(sync.result.value?.totalCount).toBe(7)
    expect(putArgs()).toEqual(['LIKE'])
  })

  it('돌아온 화면의 요청 중에 떠난 화면의 요청이 끝나면, 돌아온 화면의 응답을 그대로 쓰지 않고 마지막 선택을 다시 보낸다', async () => {
    const left = deferred<EtfRatingResult>()
    const back = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(left.promise)
    vi.mocked(putEtfRating).mockReturnValueOnce(back.promise)
    vi.mocked(putEtfRating).mockResolvedValueOnce(result('DISLIKE'))
    const { sync, tickerRef } = await setup()

    sync.select('LIKE') // 떠난 화면의 요청
    tickerRef.value = '000001'
    await flushPromises()
    tickerRef.value = TICKER
    await flushPromises()
    sync.select('DISLIKE') // 돌아온 화면의 요청
    await flushPromises()

    // 떠난 화면의 LIKE가 나중에 반영돼 서버는 좋아요다. 그 응답이 먼저 오고, 돌아온 화면의 응답은 늦게 온다
    vi.mocked(fetchEtfRating).mockResolvedValue(result('LIKE'))
    left.resolve(result('LIKE'))
    await flushPromises()
    back.resolve(result('DISLIKE'))
    await flushPromises()

    expect(putArgs()).toEqual(['LIKE', 'DISLIKE', 'DISLIKE'])
    expect(sync.myRating.value).toBe('DISLIKE')
  })

  it('요청이 로그인 만료로 실패하며 그사이 로그인 상태가 풀렸으면, 같은 화면에서는 첫 클릭에 로그인 안내를 요청한다', async () => {
    const put = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(put.promise)
    const { sync, auth } = await setup()

    sync.select('LIKE')
    auth.logout() // 다시 발급도 실패해 HTTP 클라이언트가 로그인 상태를 지운 뒤 오류를 돌려준다
    put.reject(new MemberAuthLostError())
    await flushPromises()

    expect(sync.needsLogin.value).toBe(true)
    expect(putEtfRating).toHaveBeenCalledTimes(1)
  })

  it('요청이 로그인 만료로 실패했어도 그사이 다른 종목으로 옮겼으면 로그인 안내를 요청하지 않는다', async () => {
    const put = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(put.promise)
    const { sync, auth, tickerRef } = await setup()

    sync.select('LIKE')
    tickerRef.value = '000001'
    auth.logout()
    put.reject(new MemberAuthLostError())
    await flushPromises()

    expect(sync.needsLogin.value).toBe(false)
  })

  it('돌아온 화면의 응답을 믿을 수 없고 서버 상태도 읽지 못하면, 마지막 선택(취소)을 이미 반영된 것으로 보지 않고 보낸다', async () => {
    const left = deferred<EtfRatingResult>()
    const back = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockReturnValueOnce(left.promise)
    vi.mocked(putEtfRating).mockReturnValueOnce(back.promise)
    vi.mocked(putEtfRating).mockResolvedValueOnce(result(null))
    const { sync, tickerRef } = await setup()

    sync.select('LIKE')
    tickerRef.value = '000001'
    await flushPromises()
    tickerRef.value = TICKER
    await flushPromises()
    sync.select('DISLIKE')
    sync.select('DISLIKE') // 마지막 선택은 취소(NONE)
    await flushPromises()

    vi.mocked(fetchEtfRating).mockRejectedValue(new ApiError(500, 'INTERNAL_ERROR', []))
    left.resolve(result('LIKE'))
    await flushPromises()
    back.resolve(result('DISLIKE'))
    await flushPromises()

    expect(putArgs()).toEqual(['LIKE', 'DISLIKE', 'NONE'])
    expect(sync.myRating.value).toBeNull()
  })

  it('실패 뒤 서버 상태를 다시 읽는 동안 누른 평가는 지워지지 않고, 새 서버 상태와 다르면 보낸다', async () => {
    const refetch = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockRejectedValueOnce(new ApiError(500, 'INTERNAL_ERROR', []))
    vi.mocked(putEtfRating).mockResolvedValueOnce(result('DISLIKE', { totalCount: 8 }))
    vi.mocked(fetchEtfRating).mockResolvedValueOnce(result(null))
    vi.mocked(fetchEtfRating).mockReturnValueOnce(refetch.promise)
    const { sync } = await setup()

    sync.select('LIKE')
    await flushPromises()
    expect(sync.myRating.value).toBeNull() // 다시 읽는 중에는 마지막으로 확인한 서버 상태
    sync.select('DISLIKE')
    await flushPromises()
    expect(sync.myRating.value).toBe('DISLIKE')

    refetch.resolve(result('LIKE'))
    await flushPromises()

    expect(putArgs()).toEqual(['LIKE', 'DISLIKE'])
    expect(sync.myRating.value).toBe('DISLIKE')
    expect(sync.result.value?.totalCount).toBe(8)
  })

  it('실패 뒤 다시 읽은 서버 상태가 그사이 누른 평가와 같으면 더 보내지 않는다', async () => {
    const refetch = deferred<EtfRatingResult>()
    vi.mocked(putEtfRating).mockRejectedValueOnce(new ApiError(500, 'INTERNAL_ERROR', []))
    vi.mocked(fetchEtfRating).mockResolvedValueOnce(result(null))
    vi.mocked(fetchEtfRating).mockReturnValueOnce(refetch.promise)
    const { sync } = await setup()

    sync.select('LIKE')
    await flushPromises()
    sync.select('DISLIKE')
    refetch.resolve(result('DISLIKE'))
    await flushPromises()

    expect(putArgs()).toEqual(['LIKE'])
    expect(sync.myRating.value).toBe('DISLIKE')
  })

  it('실패 뒤 다시 읽기도 실패하면 마지막으로 확인한 서버 상태를 그대로 두고 오류를 표시한다', async () => {
    vi.mocked(fetchEtfRating).mockResolvedValueOnce(result('DISLIKE'))
    vi.mocked(fetchEtfRating).mockRejectedValueOnce(new ApiError(500, 'INTERNAL_ERROR', []))
    vi.mocked(putEtfRating).mockRejectedValueOnce(new ApiError(500, 'INTERNAL_ERROR', []))
    const { sync } = await setup()

    sync.select('LIKE')
    await flushPromises()

    expect(sync.myRating.value).toBe('DISLIKE')
    expect(sync.result.value?.totalCount).toBe(6)
    expect(sync.isError.value).toBe(true)
  })
})
