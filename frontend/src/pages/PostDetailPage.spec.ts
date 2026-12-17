import { describe, expect, it, vi, beforeEach } from 'vitest'
import { computed, reactive, ref } from 'vue'
import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { ApiError, createAuthCanceledError } from '@/shared/api'
import PostDetailPage from './PostDetailPage.vue'
import type { PostDetailItem } from '@/features/community'

type DeleteCallbacks = { onSuccess?: () => void; onError?: (error: unknown) => void }

const { mockRouter, mockToast } = vi.hoisted(() => ({
  mockRouter: { push: vi.fn<() => void>(), replace: vi.fn<() => void>() },
  mockToast: { show: vi.fn<(msg: string) => number>() },
}))

// 아래 둘은 useRoute·useDeletePost를 부를 때 읽으므로 hoisted 밖에 둔다.
// 경로는 반응형이라 같은 상세 화면에서 다른 글로 바뀌는 경우(뒤로 가기 등)를 재현한다
const mockRoute = reactive({ params: { postId: '42' }, fullPath: '/community/42' })
const mockDelete = {
  mutate: vi.fn<(postId: number, callbacks: DeleteCallbacks) => void>(),
  isPending: ref(false),
}

// 팔로우 요청 동작은 useFollowMember.spec이 본다. 여기서는 버튼 표시와 연결만 본다
const mockAuth = reactive({ isLoggedIn: true })
const mockFollow = {
  follow: { isPending: ref(false), isError: ref(false), reset: vi.fn<() => void>() },
  toggleFollow: vi.fn<(memberId: number, following: boolean) => void>(),
}

vi.mock('@/features/auth', () => ({ useAuthStore: () => mockAuth }))
vi.mock('@/features/member', () => ({ useFollowMember: () => mockFollow }))

vi.mock('@/features/community', async () => {
  // 작성자 표시는 실제 컴포넌트로 그려 회원 페이지 링크를 확인한다
  const actual =
    await vi.importActual<typeof import('@/features/community')>('@/features/community')
  return {
    PostAuthor: actual.PostAuthor,
    communityKeys: actual.communityKeys,
    usePostDetail: vi.fn<typeof import('@/features/community').usePostDetail>(),
    useDeletePost: () => mockDelete,
    CommentList: {
      name: 'CommentList',
      props: ['postId'],
      template: '<section>댓글 목록</section>',
    },
    CommentForm: { name: 'CommentForm', props: ['postId'], template: '<form>댓글 쓰기</form>' },
  }
})

vi.mock('vue-router', async () => {
  const actual = await vi.importActual<typeof import('vue-router')>('vue-router')
  return {
    ...actual,
    useRoute: () => mockRoute,
    useRouter: () => mockRouter,
  }
})

vi.mock('@/shared/composables/useToast', () => ({
  useToast: () => mockToast,
}))

import { usePostDetail } from '@/features/community'

const basePost: PostDetailItem = {
  id: 42,
  title: '테스트 제목',
  content: '테스트 내용',
  authorMemberId: 7,
  authorNickname: '닉네임',
  characterType: null,
  createdAt: '2026-01-01T09:00:00+09:00',
  updatedAt: null,
  isOwner: false,
  commentCount: 3,
  etfTicker: null,
  etfIsDelisted: null,
  authorFollowing: false,
}

// 마운트마다 새로 만든다. 앞 테스트의 화면이 같은 값을 지켜보지 않게 한다
let detailError = ref<Error | null>(null)

function mountWith(overrides: Partial<PostDetailItem> = {}, { error = null as Error | null } = {}) {
  detailError = ref(error)
  const currentError = detailError
  vi.mocked(usePostDetail).mockReturnValue({
    data: ref(error !== null ? undefined : { ...basePost, ...overrides }),
    isPending: ref(false),
    isError: computed(() => currentError.value !== null),
    error: currentError,
    refetch: vi.fn<() => void>(),
  } as unknown as ReturnType<typeof usePostDetail>)
  return mount(PostDetailPage, {
    global: {
      stubs: {
        RouterLink: RouterLinkStub,
        AppLayout: { template: '<slot />' },
        BaseErrorState: { template: '<div>오류</div>', emits: ['retry'] },
        BaseSkeleton: { template: '<div />' },
        teleport: true,
      },
    },
  })
}

describe('PostDetailPage', () => {
  beforeEach(() => {
    mockRoute.params.postId = '42'
    mockDelete.isPending.value = false
    mockAuth.isLoggedIn = true
    mockFollow.follow.isPending.value = false
    mockFollow.follow.isError.value = false
    vi.clearAllMocks()
  })

  it('제목과 본문을 표시한다', () => {
    const w = mountWith()
    expect(w.text()).toContain('테스트 제목')
    expect(w.text()).toContain('테스트 내용')
  })

  it('본문 HTML 태그를 이스케이프한다', () => {
    const w = mountWith({ content: '<script>alert(1)</script>' })
    expect(w.find('script').exists()).toBe(false)
    expect(w.text()).toContain('<script>alert(1)</script>')
  })

  it('isOwner가 true면 수정·삭제 버튼을 표시한다', () => {
    const w = mountWith({ isOwner: true })
    expect(w.find('[data-testid="edit-button"]').exists()).toBe(true)
    expect(w.find('button[data-testid="delete-button"]').exists()).toBe(true)
  })

  it('수정 버튼은 그 글의 수정 화면으로 간다 (MVP-C04)', () => {
    const w = mountWith({ isOwner: true })
    expect(w.findAllComponents(RouterLinkStub).map((link) => link.props('to'))).toContain(
      '/community/42/edit',
    )
  })

  it('isOwner가 false면 수정·삭제 버튼을 표시하지 않는다', () => {
    const w = mountWith({ isOwner: false })
    expect(w.find('[data-testid="edit-button"]').exists()).toBe(false)
    expect(w.find('button[data-testid="delete-button"]').exists()).toBe(false)
  })

  describe('회원 페이지 진입점 (MVP-C10)', () => {
    const authorLinks = (w: ReturnType<typeof mountWith>) =>
      w
        .findAllComponents(RouterLinkStub)
        .filter((link) => String(link.props('to')).startsWith('/members/'))

    it('작성자 닉네임과 캐릭터를 누르면 그 회원 페이지로 간다', () => {
      const links = authorLinks(mountWith())
      expect(links).toHaveLength(1)
      expect(links[0]!.props('to')).toBe('/members/7')
      expect(links[0]!.text()).toContain('닉네임')
      expect(links[0]!.find('img').exists()).toBe(true)
    })

    it("탈퇴한 회원의 '탈퇴한 회원'과 빈 회색 원은 링크가 아니다", () => {
      expect(authorLinks(mountWith({ authorMemberId: null, authorNickname: null }))).toHaveLength(0)
    })
  })

  describe('작성자 팔로우 버튼 (MVP-C02, MVP-C18)', () => {
    const followButton = (w: ReturnType<typeof mountWith>) =>
      w.find('[data-testid="follow-button"]')

    it('다른 회원의 글이면 작성자 영역에 지금 팔로우 상태대로 버튼을 보인다', () => {
      expect(followButton(mountWith({ authorFollowing: false })).text()).toBe('팔로우')
      expect(followButton(mountWith({ authorFollowing: true })).text()).toBe('팔로잉')
      expect(mountWith().find('header [data-testid="follow-button"]').exists()).toBe(true)
    })

    it('댓글 쓰기 버튼과 겹치지 않게 보조 버튼 모양으로 둔다', () => {
      const w = mountWith({ authorFollowing: false })
      expect(followButton(w).classes().join(' ')).not.toContain('bg-ink')
    })

    it('누르면 확인창 없이 그 작성자의 팔로우 상태를 바꾸도록 요청한다', async () => {
      const w = mountWith({ authorFollowing: true })
      await followButton(w).trigger('click')
      expect(mockFollow.toggleFollow).toHaveBeenCalledWith(7, true)
      expect(w.find('[role="dialog"]').exists()).toBe(false)
    })

    it('요청 중에는 버튼이 비활성화되고, 실패하면 버튼을 그대로 두고 안내한다', async () => {
      const w = mountWith({ authorFollowing: false })
      mockFollow.follow.isPending.value = true
      await flushPromises()
      expect(followButton(w).attributes('disabled')).toBeDefined()
      mockFollow.follow.isPending.value = false
      mockFollow.follow.isError.value = true
      await flushPromises()
      expect(followButton(w).text()).toBe('팔로우')
      expect(w.text()).toContain('잠시 후 다시 시도해 주세요')
    })

    it('본인 글에는 버튼이 없다', () => {
      expect(followButton(mountWith({ isOwner: true, authorFollowing: null })).exists()).toBe(false)
    })

    it('탈퇴한 작성자의 글에는 버튼이 없다', () => {
      const w = mountWith({ authorMemberId: null, authorNickname: null, authorFollowing: null })
      expect(followButton(w).exists()).toBe(false)
      mockAuth.isLoggedIn = false
      const guest = mountWith({ authorMemberId: null, authorNickname: null, authorFollowing: null })
      expect(followButton(guest).exists()).toBe(false)
    })

    it('비회원에게는 캐시에 팔로우 상태가 남아 있어도 팔로우로 보인다', () => {
      mockAuth.isLoggedIn = false
      expect(followButton(mountWith({ authorFollowing: true })).text()).toBe('팔로우')
    })

    it('비회원이 누르면 로그인 안내 후 같은 글 상세로 돌아오게 하고 팔로우는 요청하지 않는다 (MVP-A03)', async () => {
      mockAuth.isLoggedIn = false
      const w = mountWith({ authorFollowing: null })
      await followButton(w).trigger('click')
      const dialog = w.find('[role="dialog"]')
      expect(dialog.text()).toContain('로그인이 필요해요')
      await dialog
        .findAll('button')
        .find((b) => b.text() === '로그인')!
        .trigger('click')
      expect(mockRouter.push).toHaveBeenCalledWith({
        path: '/login',
        query: { returnTo: '/community/42' },
      })
      expect(mockFollow.toggleFollow).not.toHaveBeenCalled()
    })
  })

  describe('탈퇴한 회원의 글 (MVP-C02, MVP-A06)', () => {
    it('닉네임 자리에 "탈퇴한 회원"을, 캐릭터 대신 빈 회색 원을 표시한다', () => {
      const w = mountWith({ authorMemberId: null, authorNickname: null })
      expect(w.find('header').text()).toContain('탈퇴한 회원')
      expect(w.find('header .bg-sunken').exists()).toBe(true)
      expect(w.find('header img').exists()).toBe(false)
    })

    it('닉네임이 응답에서 빠져 와도 탈퇴한 회원으로 보고 수정·삭제 버튼을 표시하지 않는다', () => {
      const w = mountWith({ authorNickname: undefined, isOwner: true })
      expect(w.find('header').text()).toContain('탈퇴한 회원')
      expect(w.find('header .bg-sunken').exists()).toBe(true)
      expect(w.find('[data-testid="edit-button"]').exists()).toBe(false)
    })

    it('isOwner가 true로 와도 수정·삭제 버튼을 표시하지 않는다', () => {
      const w = mountWith({ authorMemberId: null, authorNickname: null, isOwner: true })
      expect(w.find('[data-testid="edit-button"]').exists()).toBe(false)
      expect(w.find('button[data-testid="delete-button"]').exists()).toBe(false)
    })
  })

  describe('ETF 태그 (MVP-C02)', () => {
    function tagLinks(w: ReturnType<typeof mountWith>) {
      return w
        .findAllComponents(RouterLinkStub)
        .filter((link) => link.props('to') === '/etf/000000')
    }

    it('ETF 태그가 있으면 그 ETF 상세 링크를 표시하고 상장폐지 배지는 없다', () => {
      const w = mountWith({ etfTicker: '000000', etfIsDelisted: false })
      expect(tagLinks(w)).toHaveLength(1)
      expect(tagLinks(w)[0]!.text()).toBe('000000')
      expect(w.text()).not.toContain('상장폐지')
    })

    it('상장폐지 ETF 태그면 "상장폐지" 배지를 함께 표시하고 같은 상세 링크로 간다', () => {
      const w = mountWith({ etfTicker: '000000', etfIsDelisted: true })
      expect(w.find('header').text()).toContain('상장폐지')
      expect(tagLinks(w)).toHaveLength(1)
    })
  })

  it('개인 의견 고지를 정확히 한 번 표시한다 (MVP-C02)', () => {
    const w = mountWith()
    expect(w.text().split('작성자 개인 의견이에요. 최종 판단은 직접 해주세요.')).toHaveLength(2)
  })

  it('updatedAt이 있으면 "(수정됨)"을 표시한다', () => {
    const w = mountWith({ updatedAt: '2026-01-02T09:00:00+09:00' })
    expect(w.text()).toContain('(수정됨)')
  })

  it('updatedAt이 없으면 "(수정됨)"을 표시하지 않는다', () => {
    const w = mountWith({ updatedAt: null })
    expect(w.text()).not.toContain('(수정됨)')
  })

  it('POST_NOT_FOUND 오류면 토스트를 띄우고 커뮤니티 목록으로 이동한다', async () => {
    mountWith({}, { error: new ApiError(404, 'POST_NOT_FOUND', []) })
    await flushPromises()
    expect(mockToast.show).toHaveBeenCalledWith('찾을 수 없는 글이에요')
    expect(mockRouter.replace).toHaveBeenCalledWith('/community')
  })

  it('POST_NOT_FOUND일 때 BaseErrorState를 표시하지 않는다', async () => {
    const w = mountWith({}, { error: new ApiError(404, 'POST_NOT_FOUND', []) })
    await flushPromises()
    expect(w.text()).not.toContain('오류')
  })

  it('서버 오류면 BaseErrorState를 표시한다', () => {
    const w = mountWith({}, { error: new ApiError(500, 'INTERNAL_ERROR', []) })
    expect(w.text()).toContain('오류')
  })

  it('글 아래에 그 글의 댓글 목록을 표시한다', () => {
    const w = mountWith()
    expect(w.findComponent({ name: 'CommentList' }).props('postId')).toBe(42)
  })

  it('댓글 재조회에서 삭제된 글이 확인되면 목록으로 이동한다', async () => {
    const w = mountWith()
    w.findComponent({ name: 'CommentList' }).vm.$emit('postNotFound')
    await flushPromises()
    expect(mockToast.show).toHaveBeenCalledWith('찾을 수 없는 글이에요')
    expect(mockRouter.replace).toHaveBeenCalledWith('/community')
  })

  it('숫자가 아닌 postId면 토스트를 띄우고 커뮤니티 목록으로 이동한다', () => {
    mockRoute.params.postId = 'abc'
    mountWith()
    expect(mockToast.show).toHaveBeenCalledWith('찾을 수 없는 글이에요')
    expect(mockRouter.replace).toHaveBeenCalledWith('/community')
  })

  it('댓글 목록 아래에 그 글의 댓글 쓰기를 둔다 (MVP-C07)', () => {
    const w = mountWith()
    expect(w.findComponent({ name: 'CommentForm' }).props('postId')).toBe(42)
    expect(w.html().indexOf('댓글 목록')).toBeLessThan(w.html().indexOf('댓글 쓰기'))
  })

  describe('글 삭제', () => {
    const dialog = (w: ReturnType<typeof mountWith>) => w.find('[role="dialog"]')
    const button = (w: ReturnType<typeof mountWith>, label: string) =>
      dialog(w)
        .findAll('button')
        .find((b) => b.text() === label)!

    async function openDialog() {
      const w = mountWith({ isOwner: true })
      await w.find('button[data-testid="delete-button"]').trigger('click')
      return w
    }

    it('삭제 버튼을 누르면 되돌릴 수 없다는 확인창을 띄운다', async () => {
      const w = await openDialog()
      expect(dialog(w).text()).toContain('삭제하면 되돌릴 수 없어요')
      expect(mockDelete.mutate).not.toHaveBeenCalled()
    })

    it('확인창에서 취소하면 삭제 요청을 보내지 않고 글을 그대로 둔다', async () => {
      const w = await openDialog()
      await button(w, '취소').trigger('click')
      expect(mockDelete.mutate).not.toHaveBeenCalled()
      expect(dialog(w).exists()).toBe(false)
      expect(w.text()).toContain('테스트 제목')
    })

    it('확인해서 삭제에 성공하면 커뮤니티 목록으로 이동한다', async () => {
      mockDelete.mutate.mockImplementation((_, { onSuccess }) => onSuccess?.())
      const w = await openDialog()
      await button(w, '삭제').trigger('click')
      expect(mockDelete.mutate).toHaveBeenCalledWith(42, expect.anything())
      expect(mockRouter.replace).toHaveBeenCalledWith('/community')
    })

    it('삭제 요청 중에는 확인 버튼을 비활성화한다', async () => {
      mockDelete.mutate.mockImplementation(() => {
        mockDelete.isPending.value = true
      })
      const w = await openDialog()
      await button(w, '삭제').trigger('click')
      expect(button(w, '삭제').attributes('disabled')).toBeDefined()
    })

    it('삭제에 성공한 뒤 상세를 다시 불러 POST_NOT_FOUND가 와도 찾을 수 없다는 안내를 띄우지 않는다', async () => {
      mockDelete.mutate.mockImplementation((_, { onSuccess }) => onSuccess?.())
      const w = await openDialog()
      await button(w, '삭제').trigger('click')
      detailError.value = new ApiError(404, 'POST_NOT_FOUND', [])
      await flushPromises()
      expect(mockToast.show).not.toHaveBeenCalled()
    })

    it('이미 삭제된 글이면 찾을 수 없다는 안내를 띄우고 목록으로 이동한다', async () => {
      mockDelete.mutate.mockImplementation((_, { onError }) =>
        onError?.(new ApiError(404, 'POST_NOT_FOUND', [])),
      )
      const w = await openDialog()
      await button(w, '삭제').trigger('click')
      expect(mockToast.show).toHaveBeenCalledWith('찾을 수 없는 글이에요')
      expect(mockRouter.replace).toHaveBeenCalledWith('/community')
    })

    it('그 밖의 이유로 실패하면 오류 안내를 띄우고 글에 남는다', async () => {
      mockDelete.mutate.mockImplementation((_, { onError }) =>
        onError?.(new ApiError(500, 'INTERNAL_ERROR', [])),
      )
      const w = await openDialog()
      await button(w, '삭제').trigger('click')
      expect(mockToast.show).toHaveBeenCalledTimes(1)
      expect(mockRouter.replace).not.toHaveBeenCalled()
      expect(w.text()).toContain('테스트 제목')
    })

    it('삭제 요청 중에는 취소 버튼을 비활성화하고 창을 닫지 않는다', async () => {
      mockDelete.mutate.mockImplementation(() => {
        mockDelete.isPending.value = true
      })
      const w = await openDialog()
      await button(w, '삭제').trigger('click')
      expect(button(w, '취소').attributes('disabled')).toBeDefined()
      await w.find('[data-scrim]').trigger('click')
      expect(dialog(w).exists()).toBe(true)
    })

    it('삭제 중 로그인이 바뀌어 취소되면 안내나 이동 없이 창만 닫는다', async () => {
      mockDelete.mutate.mockImplementation((_, { onError }) => onError?.(createAuthCanceledError()))
      const w = await openDialog()
      await button(w, '삭제').trigger('click')
      expect(mockToast.show).not.toHaveBeenCalled()
      expect(mockRouter.replace).not.toHaveBeenCalled()
      expect(dialog(w).exists()).toBe(false)
    })

    it('A 글에서 연 확인창은 같은 화면이 B 글로 바뀌면 닫혀 B 삭제 요청이 나가지 않고, B에서 다시 열어야 B를 지운다', async () => {
      const w = await openDialog()
      mockRoute.params.postId = '43'
      await flushPromises()
      expect(dialog(w).exists()).toBe(false)
      expect(mockDelete.mutate).not.toHaveBeenCalled()

      await w.find('button[data-testid="delete-button"]').trigger('click')
      await button(w, '삭제').trigger('click')
      expect(mockDelete.mutate).toHaveBeenCalledTimes(1)
      expect(mockDelete.mutate).toHaveBeenCalledWith(43, expect.anything())
      expect(mockDelete.mutate).not.toHaveBeenCalledWith(42, expect.anything())
    })

    it('A 글 삭제 중 화면이 B 글로 바뀌면 A가 성공해도 B 화면에서 이동하지 않는다', async () => {
      let callbacks: DeleteCallbacks = {}
      mockDelete.mutate.mockImplementation((_, c) => {
        callbacks = c
      })
      const w = await openDialog()
      await button(w, '삭제').trigger('click')
      mockRoute.params.postId = '43'
      await flushPromises()

      callbacks.onSuccess?.()
      callbacks.onError?.(new ApiError(404, 'POST_NOT_FOUND', []))
      expect(mockRouter.replace).not.toHaveBeenCalled()
      expect(mockToast.show).not.toHaveBeenCalled()
    })

    it('A 글을 지운 뒤 B 글로 바뀌어 B가 POST_NOT_FOUND면 찾을 수 없다는 안내를 띄운다', async () => {
      mockDelete.mutate.mockImplementation((_, { onSuccess }) => onSuccess?.())
      const w = await openDialog()
      await button(w, '삭제').trigger('click')
      mockRoute.params.postId = '43'
      await flushPromises()
      detailError.value = new ApiError(404, 'POST_NOT_FOUND', [])
      await flushPromises()
      expect(mockToast.show).toHaveBeenCalledWith('찾을 수 없는 글이에요')
    })
  })
})
