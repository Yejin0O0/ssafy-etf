import { describe, expect, it, vi } from 'vitest'
import { ref } from 'vue'
import { mount } from '@vue/test-utils'
import { RouterLinkStub } from '@vue/test-utils'
import { ApiError } from '@/shared/api'
import PostDetailPage from './PostDetailPage.vue'
import type { PostDetailItem } from '@/features/community'

vi.mock('@/features/community', () => ({
  usePostDetail: vi.fn<typeof import('@/features/community').usePostDetail>(),
}))

vi.mock('vue-router', async () => {
  const actual = await vi.importActual<typeof import('vue-router')>('vue-router')
  return {
    ...actual,
    useRoute: () => ({ params: { postId: '42' } }),
    useRouter: () => ({ push: vi.fn<() => void>() }),
  }
})

import { usePostDetail } from '@/features/community'

const basePost: PostDetailItem = {
  id: 42,
  title: '테스트 제목',
  content: '테스트 내용',
  authorNickname: '닉네임',
  characterType: null,
  createdAt: '2026-01-01T09:00:00+09:00',
  updatedAt: null,
  isOwner: false,
  commentCount: 3,
  etfTicker: null,
  etfIsDelisted: null,
}

function mountWith(overrides: Partial<PostDetailItem> = {}, { error = null as Error | null } = {}) {
  const isError = error !== null
  vi.mocked(usePostDetail).mockReturnValue({
    data: ref(isError ? undefined : { ...basePost, ...overrides }),
    isPending: ref(false),
    isError: ref(isError),
    error: ref(error),
    refetch: vi.fn<() => void>(),
  } as unknown as ReturnType<typeof usePostDetail>)
  return mount(PostDetailPage, {
    global: {
      stubs: {
        RouterLink: RouterLinkStub,
        AppLayout: { template: '<slot />' },
        BaseErrorState: { template: '<div>오류</div>', emits: ['retry'] },
        BaseSkeleton: { template: '<div />' },
      },
    },
  })
}

describe('PostDetailPage', () => {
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
    expect(w.text()).toContain('수정')
    expect(w.text()).toContain('삭제')
  })

  it('isOwner가 false면 수정·삭제 버튼을 표시하지 않는다', () => {
    const w = mountWith({ isOwner: false })
    expect(w.text()).not.toContain('수정')
    expect(w.text()).not.toContain('삭제')
  })

  it('updatedAt이 있으면 "(수정됨)"을 표시한다', () => {
    const w = mountWith({ updatedAt: '2026-01-02T09:00:00+09:00' })
    expect(w.text()).toContain('(수정됨)')
  })

  it('updatedAt이 없으면 "(수정됨)"을 표시하지 않는다', () => {
    const w = mountWith({ updatedAt: null })
    expect(w.text()).not.toContain('(수정됨)')
  })

  it('POST_NOT_FOUND 오류면 "찾을 수 없는 글이에요"를 표시한다', () => {
    const w = mountWith({}, { error: new ApiError(404, 'POST_NOT_FOUND', []) })
    expect(w.text()).toContain('찾을 수 없는 글이에요')
    expect(w.text()).not.toContain('오류')
  })

  it('서버 오류면 BaseErrorState를 표시한다', () => {
    const w = mountWith({}, { error: new ApiError(500, 'INTERNAL_ERROR', []) })
    expect(w.text()).toContain('오류')
    expect(w.text()).not.toContain('찾을 수 없는 글이에요')
  })
})
