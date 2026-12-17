import { describe, expect, it, vi, beforeEach } from 'vitest'
import { ref, toValue } from 'vue'
import { mount, RouterLinkStub } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import CommentList from './CommentList.vue'
import type { CommentItem } from '../api/communityApi'
import { communityKeys } from '../api/communityKeys'
import peekLine from '@/assets/characters/peek-line.webp'
import { ApiError, createAuthCanceledError } from '@/shared/api'

type DeleteInput = { postId: number; commentId: number }
type DeleteCallbacks = { onSuccess?: () => void; onError?: (error: unknown) => void }

const { mockToast } = vi.hoisted(() => ({
  mockToast: { show: vi.fn<(msg: string) => number>() },
}))

// useDeleteComment를 부를 때 읽으므로 hoisted 밖에 둔다
const mockDelete = {
  mutate: vi.fn<(input: DeleteInput, callbacks: DeleteCallbacks) => void>(),
  isPending: ref(false),
  variables: ref<DeleteInput | undefined>(undefined),
}

vi.mock('../api/useCommentList', () => ({
  useCommentList: vi.fn<typeof import('../api/useCommentList').useCommentList>(),
}))
vi.mock('../api/useDeleteComment', () => ({ useDeleteComment: () => mockDelete }))
vi.mock('@/shared/composables/useToast', () => ({ useToast: () => mockToast }))

import { useCommentList } from '../api/useCommentList'

const baseComment: CommentItem = {
  id: 1,
  content: '테스트 댓글',
  authorMemberId: 7,
  authorNickname: '닉네임',
  characterType: null,
  createdAt: '2026-01-01T09:00:00+09:00',
  updatedAt: null,
  isOwner: false,
}

const comment = (overrides: Partial<CommentItem> = {}): CommentItem => ({
  ...baseComment,
  ...overrides,
})

function mountWith(
  comments: CommentItem[] | undefined,
  { isPending = false, error = null as Error | null, confirmed = [] as CommentItem[] } = {},
) {
  const queryClient = new QueryClient()
  queryClient.setQueryData(communityKeys.confirmedComments(42), confirmed)
  const refetch = vi.fn<() => void>()
  const data = ref(comments === undefined ? undefined : { items: comments })
  vi.mocked(useCommentList).mockReturnValue({
    data,
    isPending: ref(isPending),
    isError: ref(error !== null),
    error: ref(error),
    refetch,
  } as unknown as ReturnType<typeof useCommentList>)
  const wrapper = mount(CommentList, {
    props: { postId: 42 },
    global: {
      plugins: [[VueQueryPlugin, { queryClient }]],
      stubs: {
        RouterLink: RouterLinkStub,
        BaseErrorState: {
          name: 'BaseErrorState',
          template: '<div>불러오지 못했어요</div>',
          emits: ['retry'],
        },
        BaseSkeleton: { template: '<div data-testid="skeleton" />' },
        teleport: true,
      },
    },
  })
  return { wrapper, refetch, data }
}

const items = (w: ReturnType<typeof mountWith>['wrapper']) => w.findAll('[data-testid="comment"]')

describe('CommentList', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    mockDelete.isPending.value = false
    mockDelete.variables.value = undefined
  })

  it('글 ID로 댓글 목록을 조회한다', () => {
    mountWith([])
    expect(toValue(vi.mocked(useCommentList).mock.calls[0]![0])).toBe(42)
  })

  it('받은 순서(오래된 순)대로 댓글을 모두 표시한다', () => {
    const { wrapper } = mountWith([
      comment({ id: 1, content: '첫 댓글' }),
      comment({ id: 2, content: '둘째 댓글' }),
      comment({ id: 3, content: '셋째 댓글' }),
    ])
    expect(items(wrapper).map((c) => c.find('p').text())).toEqual([
      '첫 댓글',
      '둘째 댓글',
      '셋째 댓글',
    ])
  })

  it('댓글 수는 표시하는 댓글 수와 같다', () => {
    const { wrapper } = mountWith([comment({ id: 1 }), comment({ id: 2 })])
    expect(wrapper.get('[data-testid="comment-count"]').text()).toBe('2')
  })

  it('댓글이 없으면 댓글 수 0을 표시한다', () => {
    const { wrapper } = mountWith([])
    expect(wrapper.get('[data-testid="comment-count"]').text()).toBe('0')
    expect(items(wrapper)).toHaveLength(0)
  })

  it('댓글 본문의 HTML을 실행하지 않고 문자로 보여준다', () => {
    const { wrapper } = mountWith([comment({ content: '<b>굵게</b><script>alert(1)</script>' })])
    expect(wrapper.find('b').exists()).toBe(false)
    expect(wrapper.find('script').exists()).toBe(false)
    expect(items(wrapper)[0]!.find('p').text()).toBe('<b>굵게</b><script>alert(1)</script>')
  })

  it('마크다운을 렌더링하지 않고 URL을 링크로 만들지 않는다', () => {
    const { wrapper } = mountWith([comment({ content: '**굵게** https://example.com' })])
    // 작성자 닉네임은 회원 페이지 링크다(MVP-C10). 본문에만 링크가 없는지 본다
    const body = items(wrapper)[0]!.find('p')
    expect(body.find('a').exists()).toBe(false)
    expect(body.find('strong').exists()).toBe(false)
    expect(body.text()).toBe('**굵게** https://example.com')
  })

  it('댓글 본문의 줄바꿈을 유지한다', () => {
    const { wrapper } = mountWith([comment({ content: '첫 줄\n둘째 줄' })])
    const body = items(wrapper)[0]!.find('p')
    expect(body.element.textContent).toBe('첫 줄\n둘째 줄')
    expect(body.classes()).toContain('whitespace-pre-line')
  })

  it('닉네임·작성자 캐릭터·작성일을 표시한다', () => {
    const { wrapper } = mountWith([comment({ authorNickname: '테스트회원' })])
    const row = items(wrapper)[0]!
    expect(row.text()).toContain('테스트회원')
    expect(row.get('img').attributes('src')).toBe(peekLine)
    expect(row.get('time').attributes('datetime')).toBe('2026-01-01T09:00:00+09:00')
  })

  it('유형 코드가 있으면 그 유형의 캐릭터를 보여준다', () => {
    const { wrapper } = mountWith([comment({ characterType: 'S-M-I' })])
    expect(items(wrapper)[0]!.get('img').attributes('src')).not.toBe(peekLine)
  })

  it('수정된 댓글에만 "(수정됨)"을 표시한다', () => {
    const { wrapper } = mountWith([
      comment({ id: 1, updatedAt: '2026-01-02T09:00:00+09:00' }),
      comment({ id: 2, updatedAt: null }),
    ])
    expect(items(wrapper)[0]!.text()).toContain('(수정됨)')
    expect(items(wrapper)[1]!.text()).not.toContain('(수정됨)')
  })

  it('본인 댓글에만 수정·삭제 버튼을 표시한다', () => {
    const { wrapper } = mountWith([
      comment({ id: 1, isOwner: true }),
      comment({ id: 2, isOwner: false }),
    ])
    const [mine, others] = items(wrapper)
    expect(mine!.find('[data-testid="comment-edit-button"]').exists()).toBe(true)
    expect(mine!.find('[data-testid="comment-delete-button"]').exists()).toBe(true)
    expect(others!.find('[data-testid="comment-edit-button"]').exists()).toBe(false)
    expect(others!.find('[data-testid="comment-delete-button"]').exists()).toBe(false)
  })

  it('다른 회원의 댓글에도 작성자 팔로우 버튼을 두지 않는다 (MVP-C18)', () => {
    const { wrapper } = mountWith([comment({ id: 1, isOwner: false })])
    expect(items(wrapper)[0]!.text()).not.toMatch(/팔로우|팔로잉/)
  })

  it('탈퇴 회원 댓글은 "탈퇴한 회원"과 빈 회색 원으로 남고 수정·삭제 버튼이 없다', () => {
    const { wrapper } = mountWith([
      comment({
        authorMemberId: null,
        authorNickname: null,
        content: '탈퇴 전 댓글',
        isOwner: true,
      }),
    ])
    const row = items(wrapper)[0]!
    expect(row.text()).toContain('탈퇴한 회원')
    expect(row.text()).toContain('탈퇴 전 댓글')
    expect(row.find('img').exists()).toBe(false)
    expect(row.find('[data-testid="withdrawn-avatar"]').exists()).toBe(true)
    expect(row.find('[data-testid="comment-edit-button"]').exists()).toBe(false)
    expect(row.find('[data-testid="comment-delete-button"]').exists()).toBe(false)
  })

  it('작성자 닉네임과 캐릭터를 누르면 그 회원 페이지로 간다 (MVP-C10)', () => {
    const { wrapper } = mountWith([comment({ authorMemberId: 9, authorNickname: '댓글작성자' })])
    const link = items(wrapper)[0]!.getComponent(RouterLinkStub)
    expect(link.props('to')).toBe('/members/9')
    expect(link.text()).toContain('댓글작성자')
    expect(link.find('img').exists()).toBe(true)
  })

  it("탈퇴 회원 댓글의 '탈퇴한 회원'과 빈 회색 원은 링크가 아니다", () => {
    const { wrapper } = mountWith([comment({ authorMemberId: null, authorNickname: null })])
    expect(items(wrapper)[0]!.findComponent(RouterLinkStub).exists()).toBe(false)
  })

  it('대댓글 버튼과 페이지 번호가 없다', () => {
    const comments = Array.from({ length: 30 }, (_, i) => comment({ id: i + 1 }))
    const { wrapper } = mountWith(comments)
    expect(items(wrapper)).toHaveLength(30)
    expect(wrapper.text()).not.toContain('답글')
    expect(wrapper.find('nav').exists()).toBe(false)
  })

  it('불러오는 중이면 스켈레톤을 표시하고 댓글 수는 표시하지 않는다', () => {
    const { wrapper } = mountWith(undefined, { isPending: true })
    expect(wrapper.find('[data-testid="skeleton"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="comment-count"]').exists()).toBe(false)
  })

  it('조회에 실패하면 오류 상태를 표시하고 다시 시도할 수 있다', async () => {
    const { wrapper, refetch } = mountWith(undefined, { error: new Error('network') })
    expect(wrapper.text()).toContain('불러오지 못했어요')
    await wrapper.findComponent({ name: 'BaseErrorState' }).vm.$emit('retry')
    expect(refetch).toHaveBeenCalled()
  })

  it('첫 조회가 대기 중이면 확인된 댓글만 표시하고 전체 개수는 숨긴다', () => {
    const { wrapper } = mountWith(undefined, {
      isPending: true,
      confirmed: [comment({ content: '저장된 댓글' })],
    })
    expect(items(wrapper)).toHaveLength(1)
    expect(wrapper.text()).toContain('저장된 댓글')
    expect(wrapper.find('[data-testid="comment-count"]').exists()).toBe(false)
  })

  it('첫 조회에 실패하면 확인된 댓글과 다시 시도 안내를 함께 표시한다', async () => {
    const { wrapper, refetch } = mountWith(undefined, {
      error: new Error('network'),
      confirmed: [comment({ content: '저장된 댓글' })],
    })
    expect(items(wrapper)).toHaveLength(1)
    expect(wrapper.text()).toContain('저장된 댓글')
    expect(wrapper.text()).toContain('불러오지 못했어요')
    expect(wrapper.find('[data-testid="comment-count"]').exists()).toBe(false)
    wrapper.findComponent({ name: 'BaseErrorState' }).vm.$emit('retry')
    expect(refetch).toHaveBeenCalledOnce()
  })

  it('댓글 재조회가 삭제된 글을 확인하면 기존 댓글이 있어도 화면 이동을 알린다', () => {
    const { wrapper } = mountWith([comment()], {
      error: new ApiError(404, 'POST_NOT_FOUND', []),
    })
    expect(wrapper.emitted('postNotFound')).toHaveLength(1)
  })

  describe('댓글 삭제', () => {
    type Wrapper = ReturnType<typeof mountWith>['wrapper']
    const dialog = (w: Wrapper) => w.find('[role="dialog"]')
    const button = (w: Wrapper, label: string) =>
      dialog(w)
        .findAll('button')
        .find((b) => b.text() === label)!

    async function openDialog() {
      const mounted = mountWith([
        comment({ id: 1, isOwner: true, content: '내 댓글' }),
        comment({ id: 2, content: '남의 댓글' }),
      ])
      await items(mounted.wrapper)[0]!
        .find('[data-testid="comment-delete-button"]')
        .trigger('click')
      return mounted
    }

    it('삭제 버튼을 누르면 되돌릴 수 없다는 확인창을 띄우고 아직 요청하지 않는다', async () => {
      const { wrapper } = await openDialog()
      expect(dialog(wrapper).text()).toContain('댓글을 삭제할까요?')
      expect(dialog(wrapper).text()).toContain('삭제하면 되돌릴 수 없어요')
      expect(mockDelete.mutate).not.toHaveBeenCalled()
    })

    it('확인창에서 취소하면 삭제 요청을 보내지 않고 댓글이 남는다', async () => {
      const { wrapper } = await openDialog()
      await button(wrapper, '취소').trigger('click')
      expect(mockDelete.mutate).not.toHaveBeenCalled()
      expect(dialog(wrapper).exists()).toBe(false)
      expect(wrapper.text()).toContain('내 댓글')
    })

    it('확인하면 그 글의 그 댓글 삭제를 요청하고, 성공하면 창을 닫는다', async () => {
      mockDelete.mutate.mockImplementation((_, { onSuccess }) => onSuccess?.())
      const { wrapper } = await openDialog()
      await button(wrapper, '삭제').trigger('click')
      expect(mockDelete.mutate).toHaveBeenCalledWith(
        { postId: 42, commentId: 1 },
        expect.anything(),
      )
      expect(dialog(wrapper).exists()).toBe(false)
      expect(mockToast.show).not.toHaveBeenCalled()
    })

    it('삭제된 댓글이 목록에서 빠지면 댓글 수가 줄고 삭제 자리 문구는 표시하지 않는다', async () => {
      const { wrapper, data } = mountWith([comment({ id: 1 }), comment({ id: 2 })])
      data.value = { items: [comment({ id: 2 })] }
      await wrapper.vm.$nextTick()
      expect(items(wrapper)).toHaveLength(1)
      expect(wrapper.find('[data-testid="comment-count"]').text()).toBe('1')
      expect(wrapper.text()).not.toContain('삭제된 댓글')
    })

    it('삭제 요청 중에는 확인·취소 버튼을 비활성화하고 창을 닫지 않는다', async () => {
      mockDelete.mutate.mockImplementation((input) => {
        mockDelete.isPending.value = true
        mockDelete.variables.value = input
      })
      const { wrapper } = await openDialog()
      await button(wrapper, '삭제').trigger('click')
      expect(button(wrapper, '삭제').attributes('disabled')).toBeDefined()
      expect(button(wrapper, '취소').attributes('disabled')).toBeDefined()
      await button(wrapper, '취소').trigger('click')
      expect(dialog(wrapper).exists()).toBe(true)
    })

    it('실패하면 오류 안내를 띄우고 댓글을 그대로 둔다', async () => {
      mockDelete.mutate.mockImplementation((_, { onError }) =>
        onError?.(new ApiError(500, 'INTERNAL_ERROR', [])),
      )
      const { wrapper } = await openDialog()
      await button(wrapper, '삭제').trigger('click')
      expect(mockToast.show).toHaveBeenCalledTimes(1)
      expect(wrapper.emitted('postNotFound')).toBeUndefined()
      expect(dialog(wrapper).exists()).toBe(false)
      expect(wrapper.text()).toContain('내 댓글')
    })

    it('글이 없거나 삭제됐으면 안내·이동을 상세 화면에 맡기려 화면 이동을 알린다', async () => {
      mockDelete.mutate.mockImplementation((_, { onError }) =>
        onError?.(new ApiError(404, 'POST_NOT_FOUND', [])),
      )
      const { wrapper } = await openDialog()
      await button(wrapper, '삭제').trigger('click')
      expect(wrapper.emitted('postNotFound')).toHaveLength(1)
      expect(mockToast.show).not.toHaveBeenCalled()
    })

    it('댓글이 없거나 이미 삭제됐으면 찾을 수 없는 댓글이라고 안내하고 글에 남는다', async () => {
      mockDelete.mutate.mockImplementation((_, { onError }) =>
        onError?.(new ApiError(404, 'COMMENT_NOT_FOUND', [])),
      )
      const { wrapper } = await openDialog()
      await button(wrapper, '삭제').trigger('click')
      expect(mockToast.show).toHaveBeenCalledWith('찾을 수 없는 댓글이에요')
      expect(wrapper.emitted('postNotFound')).toBeUndefined()
    })

    it('요청 중 로그인이 바뀌어 취소되면 앞 계정의 결과를 안내하지 않는다', async () => {
      mockDelete.mutate.mockImplementation((_, { onError }) => onError?.(createAuthCanceledError()))
      const { wrapper } = await openDialog()
      await button(wrapper, '삭제').trigger('click')
      expect(mockToast.show).not.toHaveBeenCalled()
      expect(wrapper.emitted('postNotFound')).toBeUndefined()
    })

    it('앞 글의 삭제가 끝나지 않았어도 다른 글에서는 확인창 버튼을 쓸 수 있다', async () => {
      mockDelete.mutate.mockImplementation((input) => {
        mockDelete.isPending.value = true
        mockDelete.variables.value = input
      })
      const { wrapper } = await openDialog()
      await button(wrapper, '삭제').trigger('click')
      await wrapper.setProps({ postId: 43 })
      await items(wrapper)[0]!.find('[data-testid="comment-delete-button"]').trigger('click')
      expect(button(wrapper, '삭제').attributes('disabled')).toBeUndefined()
      expect(button(wrapper, '취소').attributes('disabled')).toBeUndefined()
    })

    it('다른 글로 바뀌면 열려 있던 확인창을 닫는다', async () => {
      const { wrapper } = await openDialog()
      await wrapper.setProps({ postId: 43 })
      expect(dialog(wrapper).exists()).toBe(false)
    })
  })
})
