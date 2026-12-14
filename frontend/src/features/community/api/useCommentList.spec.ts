import { describe, expect, it, vi, beforeEach } from 'vitest'
import { defineComponent } from 'vue'
import { flushPromises, mount } from '@vue/test-utils'
import { VueQueryPlugin, QueryClient } from '@tanstack/vue-query'

vi.mock('./communityApi', () => ({
  fetchComments: vi.fn<typeof import('./communityApi').fetchComments>(),
}))

import { useCommentList } from './useCommentList'
import { fetchComments } from './communityApi'
import { communityKeys } from './communityKeys'

function mountHook(postId: number, confirmed?: { id: number }[]) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  if (confirmed) queryClient.setQueryData(communityKeys.confirmedComments(postId), confirmed)
  mount(
    defineComponent({
      setup() {
        useCommentList(postId)
        return {}
      },
      template: '<div />',
    }),
    { global: { plugins: [[VueQueryPlugin, { queryClient }]] } },
  )
  return queryClient
}

describe('useCommentList', () => {
  beforeEach(() => vi.clearAllMocks())

  it('유효한 postId면 fetchComments를 호출한다', async () => {
    vi.mocked(fetchComments).mockResolvedValue({ items: [] })
    mountHook(42)
    await vi.waitFor(() => expect(vi.mocked(fetchComments)).toHaveBeenCalledWith(42))
  })

  it('postId가 NaN이면 fetchComments를 호출하지 않는다', async () => {
    mountHook(NaN)
    await flushPromises()
    expect(vi.mocked(fetchComments)).not.toHaveBeenCalled()
  })

  it('조회를 시작하기 전에 확인된 댓글은 전체 목록을 받으면 확인 캐시에서 정리해 서버 목록을 따른다', async () => {
    // 이 탭에서 쓴 댓글 7을 다른 탭에서 지웠다. 전체 목록에는 없다
    vi.mocked(fetchComments).mockResolvedValue({ items: [] })
    const queryClient = mountHook(42, [{ id: 7 }])

    await vi.waitFor(() =>
      expect(queryClient.getQueryData(communityKeys.comments(42))).toEqual({ items: [] }),
    )
    expect(queryClient.getQueryData(communityKeys.confirmedComments(42))).toEqual([])
  })

  it('조회 중에 새로 확인된 댓글은 그 조회 결과로 정리하지 않는다', async () => {
    let finish!: (value: { items: never[] }) => void
    vi.mocked(fetchComments).mockReturnValue(
      new Promise((resolve) => {
        finish = resolve
      }),
    )
    const queryClient = mountHook(42, [{ id: 7 }])
    await vi.waitFor(() => expect(fetchComments).toHaveBeenCalled())
    queryClient.setQueryData(communityKeys.confirmedComments(42), [{ id: 7 }, { id: 9 }])

    finish({ items: [] })

    await vi.waitFor(() =>
      expect(queryClient.getQueryData(communityKeys.confirmedComments(42))).toEqual([{ id: 9 }]),
    )
  })

  it('취소된 조회의 응답이 늦게 와도 확인 캐시를 바꾸지 않는다', async () => {
    let finish!: (value: { items: never[] }) => void
    vi.mocked(fetchComments).mockReturnValue(
      new Promise((resolve) => {
        finish = resolve
      }),
    )
    const queryClient = mountHook(42, [{ id: 7 }, { id: 8 }])
    await vi.waitFor(() => expect(fetchComments).toHaveBeenCalled())

    // 댓글 삭제 등이 진행 중인 조회를 멈췄다
    await queryClient.cancelQueries({ queryKey: communityKeys.comments(42), exact: true })
    finish({ items: [] })
    await flushPromises()

    expect(queryClient.getQueryData(communityKeys.confirmedComments(42))).toEqual([
      { id: 7 },
      { id: 8 },
    ])
  })
})
