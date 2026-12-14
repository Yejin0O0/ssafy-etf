import { describe, expect, it, vi, beforeEach } from 'vitest'
import { ref, toValue } from 'vue'
import { mount } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import CommentList from './CommentList.vue'
import type { CommentItem } from '../api/communityApi'
import { communityKeys } from '../api/communityKeys'
import peekLine from '@/assets/characters/peek-line.webp'
import { ApiError } from '@/shared/api'

vi.mock('../api/useCommentList', () => ({
  useCommentList: vi.fn<typeof import('../api/useCommentList').useCommentList>(),
}))

import { useCommentList } from '../api/useCommentList'

const baseComment: CommentItem = {
  id: 1,
  content: '테스트 댓글',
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
  vi.mocked(useCommentList).mockReturnValue({
    data: ref(comments === undefined ? undefined : { items: comments }),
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
        BaseErrorState: {
          name: 'BaseErrorState',
          template: '<div>불러오지 못했어요</div>',
          emits: ['retry'],
        },
        BaseSkeleton: { template: '<div data-testid="skeleton" />' },
      },
    },
  })
  return { wrapper, refetch }
}

const items = (w: ReturnType<typeof mountWith>['wrapper']) => w.findAll('[data-testid="comment"]')

describe('CommentList', () => {
  beforeEach(() => vi.clearAllMocks())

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
    expect(wrapper.find('a').exists()).toBe(false)
    expect(wrapper.find('strong').exists()).toBe(false)
    expect(items(wrapper)[0]!.find('p').text()).toBe('**굵게** https://example.com')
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

  it('탈퇴 회원 댓글은 "탈퇴한 회원"과 빈 회색 원으로 남고 수정·삭제 버튼이 없다', () => {
    const { wrapper } = mountWith([
      comment({ authorNickname: null, content: '탈퇴 전 댓글', isOwner: true }),
    ])
    const row = items(wrapper)[0]!
    expect(row.text()).toContain('탈퇴한 회원')
    expect(row.text()).toContain('탈퇴 전 댓글')
    expect(row.find('img').exists()).toBe(false)
    expect(row.find('[data-testid="withdrawn-avatar"]').exists()).toBe(true)
    expect(row.find('[data-testid="comment-edit-button"]').exists()).toBe(false)
    expect(row.find('[data-testid="comment-delete-button"]').exists()).toBe(false)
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
})
