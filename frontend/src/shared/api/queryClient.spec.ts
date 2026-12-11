import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { computed, defineComponent, h, ref } from 'vue'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { useQuery, VueQueryPlugin, type QueryClient } from '@tanstack/vue-query'

import { ApiError, NetworkError } from './errors'
import { createQueryClient, syncQueriesWithAuth } from './queryClient'
import { createAuthCanceledError } from './client'

function retry(error: Error, failureCount = 0) {
  const option = createQueryClient().getDefaultOptions().queries?.retry
  if (typeof option !== 'function') throw new Error('retry는 함수여야 한다')
  return option(failureCount, error)
}

describe('createQueryClient 재시도', () => {
  it('인증 전환으로 취소된 이전 계정의 조회를 다시 요청하지 않는다', () => {
    expect(retry(createAuthCanceledError())).toBe(false)
  })
  it('4xx는 다시 요청하지 않는다', () => {
    expect(retry(new ApiError(404, 'RESOURCE_NOT_FOUND', []))).toBe(false)
  })

  it('5xx와 네트워크 오류는 1회만 다시 요청한다', () => {
    expect(retry(new ApiError(500, 'INTERNAL_ERROR', []))).toBe(true)
    expect(retry(new NetworkError('offline'))).toBe(true)
    expect(retry(new NetworkError('offline'), 1)).toBe(false)
  })
})

type Deferred = { resolve: (value: string) => void; reject: (error: unknown) => void }

let client: QueryClient
let generation: ReturnType<typeof ref<number>>
let loggedIn: ReturnType<typeof ref<boolean>>
let stop: () => void
let wrapper: VueWrapper | undefined

describe('syncQueriesWithAuth', () => {
  beforeEach(() => {
    client = createQueryClient()
    generation = ref(0)
    loggedIn = ref(false)
    stop = syncQueriesWithAuth(client, {
      generation: () => generation.value!,
      isLoggedIn: () => loggedIn.value!,
    })
  })
  afterEach(() => {
    wrapper?.unmount()
    wrapper = undefined
    stop()
    client.clear()
  })

  /** 요청마다 응답 시점을 테스트가 정하는 조회 함수 */
  function deferredFetcher() {
    const calls: Deferred[] = []
    const fn = vi.fn<() => Promise<string>>(
      () =>
        new Promise<string>((resolve, reject) => {
          calls.push({ resolve, reject })
        }),
    )
    return { fn, calls }
  }

  function mountQuery(setup: () => { data: { value: string | undefined } }) {
    wrapper = mount(
      defineComponent({
        setup() {
          const { data } = setup()
          return () => h('p', data.value ?? '불러오는 중')
        },
      }),
      { global: { plugins: [[VueQueryPlugin, { queryClient: client }]] } },
    )
    return wrapper
  }

  it('첫 조회 중에 인증 세대가 바뀌면 화면이 관찰 중인 조회를 다시 불러와 표시한다', async () => {
    const posts = deferredFetcher()
    const view = mountQuery(() =>
      useQuery({ queryKey: ['community', 'posts', 0], queryFn: posts.fn }),
    )
    await flushPromises()
    expect(posts.fn).toHaveBeenCalledTimes(1)

    generation.value!++ // 로그아웃
    await flushPromises()

    expect(posts.fn).toHaveBeenCalledTimes(2)
    posts.calls[1]!.resolve('테스트 글 목록')
    await flushPromises()
    expect(view.text()).toBe('테스트 글 목록')
  })

  it('인증 세대가 바뀌면 화면이 관찰하지 않는 조회의 캐시를 지운다', async () => {
    client.setQueryData(['my-info', 0], '이전 회원')

    generation.value!++
    await flushPromises()

    expect(client.getQueryData(['my-info', 0])).toBeUndefined()
    expect(client.getQueryCache().find({ queryKey: ['my-info', 0] })).toBeUndefined()
  })

  it('키에 인증 세대가 들어간 조회는 이전 키를 다시 부르지 않고, 로그아웃으로 꺼진 조회는 요청하지 않는다', async () => {
    loggedIn.value = true
    const myInfo = vi.fn<() => Promise<string>>(async () => `회원${generation.value}`)
    mountQuery(() =>
      useQuery({
        queryKey: computed(() => ['my-info', generation.value]),
        queryFn: myInfo,
        enabled: computed(() => loggedIn.value!),
      }),
    )
    await flushPromises()
    expect(myInfo).toHaveBeenCalledTimes(1)

    // 로그아웃: 세대가 먼저 바뀌고 같은 동기 흐름에서 로그인 상태가 꺼진다
    generation.value!++
    loggedIn.value = false
    await flushPromises()

    expect(myInfo).toHaveBeenCalledTimes(1)
    expect(client.getQueryData(['my-info', 0])).toBeUndefined()
  })

  it('화면이 관찰 중인 조회는 이전 계정 데이터를 지운 뒤 새로 불러온다', async () => {
    const posts = deferredFetcher()
    const view = mountQuery(() =>
      useQuery({ queryKey: ['community', 'posts', 0], queryFn: posts.fn }),
    )
    await flushPromises()
    posts.calls[0]!.resolve('A 계정으로 본 목록')
    await flushPromises()
    expect(view.text()).toBe('A 계정으로 본 목록')

    generation.value!++ // B 계정으로 전환
    await flushPromises()

    expect(client.getQueryData(['community', 'posts', 0])).toBeUndefined()
    expect(view.text()).toBe('불러오는 중')
    expect(posts.fn).toHaveBeenCalledTimes(2)
    posts.calls[1]!.resolve('B 계정으로 본 목록')
    await flushPromises()
    expect(view.text()).toBe('B 계정으로 본 목록')
  })

  it('인증 세대가 바뀌기 전에 시작한 요청이 늦게 끝나도 화면·캐시에 반영하지 않는다', async () => {
    const posts = deferredFetcher()
    const view = mountQuery(() =>
      useQuery({ queryKey: ['community', 'posts', 0], queryFn: posts.fn }),
    )
    await flushPromises()

    generation.value!++
    await flushPromises()
    posts.calls[1]!.resolve('새 세대 목록')
    await flushPromises()
    posts.calls[0]!.resolve('이전 세대 목록')
    await flushPromises()

    expect(view.text()).toBe('새 세대 목록')
    expect(client.getQueryData(['community', 'posts', 0])).toBe('새 세대 목록')
  })

  it('이전 세대 요청이 새 요청보다 먼저 끝나도 반영하지 않는다', async () => {
    const posts = deferredFetcher()
    const view = mountQuery(() =>
      useQuery({ queryKey: ['community', 'posts', 0], queryFn: posts.fn }),
    )
    await flushPromises()

    generation.value!++
    await flushPromises()
    posts.calls[0]!.resolve('이전 세대 목록')
    await flushPromises()

    expect(view.text()).toBe('불러오는 중')
    expect(client.getQueryData(['community', 'posts', 0])).toBeUndefined()
  })

  it('인증 세대가 그대로인 채 비회원에서 로그인으로 바뀌면 화면이 보는 조회를 새 인증으로 다시 부른다', async () => {
    const posts = deferredFetcher()
    const view = mountQuery(() => useQuery({ queryKey: ['etf', 'list'], queryFn: posts.fn }))
    await flushPromises()
    posts.calls[0]!.resolve('비회원 기준 목록')
    await flushPromises()

    // 다른 탭 알림이나 시작 복원의 재발급이 같은 로그인을 되찾으면 세대는 그대로다
    loggedIn.value = true
    await flushPromises()

    expect(posts.fn).toHaveBeenCalledTimes(2)
    posts.calls[1]!.resolve('회원 기준 목록')
    await flushPromises()
    expect(view.text()).toBe('회원 기준 목록')
  })

  it('로그인할 때 세대와 로그인 상태가 함께 바뀌어도 한 번만 다시 부른다', async () => {
    const posts = deferredFetcher()
    mountQuery(() => useQuery({ queryKey: ['etf', 'list'], queryFn: posts.fn }))
    await flushPromises()
    posts.calls[0]!.resolve('비회원 기준 목록')
    await flushPromises()

    generation.value!++
    loggedIn.value = true
    await flushPromises()

    expect(posts.fn).toHaveBeenCalledTimes(2)
  })

  it('같은 세대의 로그인 복원은 진행 중인 첫 비회원 조회를 교체한다', async () => {
    const posts = deferredFetcher()
    const key = ['community', 'post', 1]
    const view = mountQuery(() => useQuery({ queryKey: key, queryFn: posts.fn }))
    await flushPromises()

    loggedIn.value = true
    await flushPromises()

    expect(posts.fn).toHaveBeenCalledTimes(2)
    posts.calls[0]!.resolve('비회원 글 상세')
    await flushPromises()
    expect(view.text()).toBe('불러오는 중')

    posts.calls[1]!.resolve('회원 글 상세')
    await flushPromises()
    expect(view.text()).toBe('회원 글 상세')
    expect(client.getQueryData(key)).toBe('회원 글 상세')
  })

  it('같은 세대의 로그인 복원은 갱신을 제외한 스냅샷을 보존한다', async () => {
    const list = deferredFetcher()
    const view = mountQuery(() =>
      useQuery({
        queryKey: ['etf', 'list'],
        queryFn: list.fn,
        meta: { refetchOnAuthRestore: false },
      }),
    )
    await flushPromises()
    list.calls[0]!.resolve('기존 기준일의 ETF 목록')
    await flushPromises()

    loggedIn.value = true
    await flushPromises()

    expect(list.fn).toHaveBeenCalledTimes(1)
    expect(view.text()).toBe('기존 기준일의 ETF 목록')

    generation.value!++
    await flushPromises()
    expect(list.fn).toHaveBeenCalledTimes(2)
  })

  it('같은 로그인에서 로그아웃 상태로 바뀌는 것만으로는 다시 부르지 않는다', async () => {
    loggedIn.value = true
    const posts = deferredFetcher()
    mountQuery(() => useQuery({ queryKey: ['etf', 'list'], queryFn: posts.fn }))
    await flushPromises()
    posts.calls[0]!.resolve('회원 기준 목록')
    await flushPromises()

    loggedIn.value = false
    await flushPromises()

    expect(posts.fn).toHaveBeenCalledTimes(1)
  })
})
