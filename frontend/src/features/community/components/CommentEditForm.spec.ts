import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { onlineManager, QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { communityKeys } from '../api/communityKeys'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import { useAuthStore } from '@/features/auth'
import { ApiError, http, NetworkError } from '@/shared/api'
import CommentList from './CommentList.vue'
import type { CommentItem } from '../api/communityApi'

// MVP-C08 댓글 수정. 상세의 댓글 목록에서 그 자리에서 고친다
const FAILED = '댓글 수정에 실패했어요. 다시 시도해 주세요.'
const mockToast = vi.hoisted(() => ({ show: vi.fn<(message: string) => void>() }))
vi.mock('@/shared/composables/useToast', () => ({ useToast: () => mockToast }))

const comment = (id: number, overrides: Partial<CommentItem> = {}): CommentItem => ({
  id,
  content: `댓글 ${id}`,
  authorNickname: '테스트회원',
  characterType: null,
  createdAt: '2026-12-14T09:00:00+09:00',
  updatedAt: null,
  isOwner: true,
  ...overrides,
})
const edited = (id: number, content: string) =>
  comment(id, { content, updatedAt: '2026-12-14T10:00:00+09:00' })

let wrapper: VueWrapper
let router: Router
let queries: QueryClient
let comments: CommentItem[]
beforeEach(() => {
  setActivePinia(createPinia())
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  comments = [comment(1), comment(2, { isOwner: false, authorNickname: '남' })]
  vi.spyOn(http, 'get').mockImplementation(async () => ({ data: { items: [...comments] } }))
})
afterEach(() => {
  wrapper?.unmount()
  queries.clear()
  vi.restoreAllMocks()
  mockToast.show.mockReset()
  document.body.innerHTML = ''
})

async function render(postId = 7) {
  useAuthStore().setAccessToken('access')
  router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/community', component: { template: '<div>목록</div>' } },
      {
        path: '/community/:postId',
        component: {
          components: { CommentList },
          props: ['postId'],
          template: '<CommentList :post-id="Number(postId)" />',
        },
        props: true,
      },
      { path: '/elsewhere', component: { template: '<div>다른 화면</div>' } },
    ],
  })
  await router.push('/community')
  await router.push(`/community/${postId}`)
  wrapper = mount(
    { template: '<RouterView />' },
    {
      global: { plugins: [router, [VueQueryPlugin, { queryClient: queries }]] },
      attachTo: document.body,
    },
  )
  await flushPromises()
}

const items = () => wrapper.findAll('[data-testid="comment"]')
const editInput = () => wrapper.find('textarea[name="comment-edit"]')
const editValue = () => (editInput().element as HTMLTextAreaElement).value
async function startEdit(index = 0) {
  await items()[index]!.get('[data-testid="comment-edit-button"]').trigger('click')
  await flushPromises()
}
async function save() {
  await wrapper.get('[data-testid="comment-edit-form"]').trigger('submit')
  await flushPromises()
}

describe('수정 시작', () => {
  it('내 댓글의 수정을 누르면 그 자리에 기존 본문이 채워진 입력창과 글자 수가 나오고 포커스가 간다', async () => {
    await render()
    await startEdit()

    expect(editValue()).toBe('댓글 1')
    expect(items()[0]!.find('[data-count="comment-edit"]').text()).toBe('4/500')
    expect(document.activeElement).toBe(editInput().element)
  })

  it('남의 댓글과 탈퇴한 회원의 댓글에는 수정 버튼이 없다', async () => {
    comments = [
      comment(2, { isOwner: false, authorNickname: '남' }),
      comment(3, { isOwner: false, authorNickname: null }),
    ]
    await render()

    expect(wrapper.find('[data-testid="comment-edit-button"]').exists()).toBe(false)
  })

  it('고치는 동안에는 다른 댓글의 수정 버튼을 숨겨 한 번에 한 댓글만 고친다', async () => {
    comments = [comment(1), comment(3)]
    await render()
    await startEdit(0)

    expect(wrapper.find('[data-testid="comment-edit-button"]').exists()).toBe(false)
    expect(wrapper.findAll('textarea[name="comment-edit"]')).toHaveLength(1)
  })

  it('저장하거나 취소해 닫으면 그 댓글의 수정 버튼으로 포커스를 돌린다', async () => {
    await render()
    await startEdit()
    await wrapper.get('[data-testid="comment-edit-cancel"]').trigger('click')
    await flushPromises()

    expect(document.activeElement).toBe(
      items()[0]!.get('[data-testid="comment-edit-button"]').element,
    )
  })

  it('취소하면 요청 없이 입력창을 닫고 원래 본문을 보여준다', async () => {
    const patch = vi.spyOn(http, 'patch')
    await render()
    await startEdit()
    await editInput().setValue('바꾸다 만 댓글')
    await wrapper.get('[data-testid="comment-edit-cancel"]').trigger('click')

    expect(editInput().exists()).toBe(false)
    expect(items()[0]!.find('p').text()).toBe('댓글 1')
    expect(patch).not.toHaveBeenCalled()
  })
})

describe('입력 검사', () => {
  it('앞뒤 공백을 빼면 빈 댓글은 보내지 않고 입력하라고 안내한다', async () => {
    const patch = vi.spyOn(http, 'patch')
    await render()
    await startEdit()
    await editInput().setValue(' \r\n　')
    await save()

    expect(patch).not.toHaveBeenCalled()
    expect(wrapper.find('[data-error]').text()).toBe('댓글을 입력해 주세요.')
  })

  it('500자는 보내고, 501자는 막는다(코드 포인트, 이모지 포함)', async () => {
    const patch = vi.spyOn(http, 'patch').mockResolvedValue({ data: edited(1, '😀'.repeat(500)) })
    await render()
    await startEdit()
    await editInput().setValue('😀'.repeat(501))
    await save()
    expect(patch).not.toHaveBeenCalled()
    expect(wrapper.find('[data-error]').text()).toBe('댓글은 500자까지 쓸 수 있어요.')

    await editInput().setValue('😀'.repeat(500))
    await save()
    expect(patch).toHaveBeenCalledTimes(1)
  })

  it('정리한 값을 보낸다: CRLF·CR은 LF로, 앞뒤 White_Space는 빼고 가운데 줄바꿈은 둔다', async () => {
    const patch = vi.spyOn(http, 'patch').mockResolvedValue({ data: edited(1, '가\n\n나') })
    await render()
    await startEdit()
    await editInput().setValue(' \r\n가\r\n\r나 　')
    await save()

    expect(patch).toHaveBeenCalledWith('/api/v1/posts/7/comments/1', { content: '가\n\n나' })
  })
})

describe('저장', () => {
  it('성공하면 입력창을 닫고 그 자리에 새 본문과 (수정됨)을 보여준다', async () => {
    vi.spyOn(http, 'patch').mockImplementation(async () => {
      comments = [edited(1, '고친 댓글'), comments[1]!]
      return { data: edited(1, '고친 댓글') }
    })
    await render()
    await startEdit()
    await editInput().setValue('고친 댓글')
    await save()

    expect(editInput().exists()).toBe(false)
    expect(items()[0]!.find('p').text()).toBe('고친 댓글')
    expect(items()[0]!.text()).toContain('(수정됨)')
    expect(items()).toHaveLength(2)
  })

  it('저장 중에는 저장·취소가 비활성이고 입력은 읽기 전용이라 연속으로 눌러도 요청은 한 번이다', async () => {
    let resolve!: (value: { data: CommentItem }) => void
    const patch = vi
      .spyOn(http, 'patch')
      .mockReturnValue(new Promise((done) => (resolve = done)) as never)
    await render()
    await startEdit()
    await editInput().setValue('고친 댓글')
    await save()
    await save()

    expect(patch).toHaveBeenCalledTimes(1)
    expect(wrapper.get('[data-testid="comment-edit-submit"]').attributes('disabled')).toBeDefined()
    expect(wrapper.get('[data-testid="comment-edit-cancel"]').attributes('disabled')).toBeDefined()
    expect(editInput().attributes('readonly')).toBeDefined()
    resolve({ data: edited(1, '고친 댓글') })
    await flushPromises()
  })

  it.each([
    ['서버 오류', new ApiError(500, 'INTERNAL_ERROR', [])],
    ['응답 없음(시간 초과)', new NetworkError('timeout')],
    ['연결 끊김', new NetworkError('offline')],
  ])('%s이면 입력을 두고 실패 문구를 보여주며 다시 누를 수 있다', async (_, error) => {
    vi.spyOn(http, 'patch').mockRejectedValue(error)
    await render()
    await startEdit()
    await editInput().setValue('고친 댓글')
    await save()

    expect(editValue()).toBe('고친 댓글')
    expect(wrapper.get('[role="alert"]').text()).toBe(FAILED)
    expect(
      wrapper.get('[data-testid="comment-edit-submit"]').attributes('disabled'),
    ).toBeUndefined()
  })

  describe('오프라인', () => {
    afterEach(() => onlineManager.setOnline(true))

    it('오프라인에서 저장해도 기다리지 않고 실패 문구를 보여준다', async () => {
      const patch = vi.spyOn(http, 'patch').mockRejectedValue(new NetworkError('offline'))
      await render()
      await startEdit()
      await editInput().setValue('고친 댓글')
      onlineManager.setOnline(false)
      await save()

      expect(patch).toHaveBeenCalledTimes(1)
      expect(wrapper.get('[role="alert"]').text()).toBe(FAILED)
      expect(editValue()).toBe('고친 댓글')
    })
  })
})

describe('거절', () => {
  it('글이 없거나 삭제돼 POST_NOT_FOUND면 찾을 수 없다고 알리고 목록으로 가며, 입력은 이어가지 않는다', async () => {
    vi.spyOn(http, 'patch').mockRejectedValue(new ApiError(404, 'POST_NOT_FOUND', []))
    await render()
    await startEdit()
    await editInput().setValue('고친 댓글')
    await save()

    expect(mockToast.show).toHaveBeenCalledWith('찾을 수 없는 글이에요')
    expect(router.currentRoute.value.path).toBe('/community')
  })

  it('댓글이 없거나 삭제돼 COMMENT_NOT_FOUND면 찾을 수 없는 댓글이라고 알리고 입력창을 닫고 목록을 다시 읽는다', async () => {
    vi.spyOn(http, 'patch').mockImplementation(async () => {
      comments = [comments[1]!]
      throw new ApiError(404, 'COMMENT_NOT_FOUND', [])
    })
    await render()
    await startEdit()
    await save()

    expect(mockToast.show).toHaveBeenCalledWith('찾을 수 없는 댓글이에요')
    expect(editInput().exists()).toBe(false)
    expect(items()).toHaveLength(1)
    expect(router.currentRoute.value.path).toBe('/community/7')
  })

  it('목록 전에 등록이 확인된 댓글이 COMMENT_NOT_FOUND여도 폼이 사라지기 전에 안내가 빠지지 않는다', async () => {
    comments = []
    vi.spyOn(http, 'patch').mockRejectedValue(new ApiError(404, 'COMMENT_NOT_FOUND', []))
    await render()
    queries.setQueryData(communityKeys.confirmedComments(7), [comment(5)])
    await flushPromises()
    await startEdit()
    await save()

    expect(mockToast.show).toHaveBeenCalledWith('찾을 수 없는 댓글이에요')
    expect(items()).toHaveLength(0)
  })

  it('FORBIDDEN이면 수정할 수 없다고 알리고 입력창을 닫으며, 다시 읽은 목록에서 수정 버튼이 사라진다', async () => {
    vi.spyOn(http, 'patch').mockImplementation(async () => {
      comments = [comment(1, { isOwner: false }), comments[1]!]
      throw new ApiError(403, 'FORBIDDEN', [])
    })
    await render()
    await startEdit()
    await save()

    expect(mockToast.show).toHaveBeenCalledWith('이 댓글은 수정할 수 없어요.')
    expect(editInput().exists()).toBe(false)
    expect(wrapper.find('[data-testid="comment-edit-button"]').exists()).toBe(false)
  })

  it('저장 중 다른 계정으로 바뀌면 이전 계정의 결과를 안내하지 않는다', async () => {
    let resolve!: (value: { data: CommentItem }) => void
    vi.spyOn(http, 'patch').mockReturnValue(new Promise((done) => (resolve = done)) as never)
    await render()
    await startEdit()
    await save()
    useAuthStore().setAccessToken('other-account')
    resolve({ data: edited(1, '댓글 1') })
    await flushPromises()

    expect(mockToast.show).not.toHaveBeenCalled()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })
})

describe('목록이 바뀔 때', () => {
  it('목록을 다시 읽어도 쓰던 수정 내용은 그대로다', async () => {
    await render()
    await startEdit()
    await editInput().setValue('쓰던 수정')
    comments = [comment(1, { content: '다른 탭에서 바뀐 본문' }), comments[1]!, comment(4)]
    await queries.invalidateQueries()
    await flushPromises()

    expect(editValue()).toBe('쓰던 수정')
  })

  it('목록 전에 등록된 댓글을 고치는 중 첫 목록이 도착해도, 확인 캐시에서 빠지는 사이에 입력창이 닫히지 않는다', async () => {
    let resolve!: (value: unknown) => void
    vi.spyOn(http, 'get').mockReturnValue(new Promise((done) => (resolve = done)) as never)
    useAuthStore().setAccessToken('access')
    queries.setQueryData(communityKeys.confirmedComments(7), [comment(5)])
    await render()
    await startEdit()
    await editInput().setValue('고치는 중')

    resolve({ data: { items: [comment(1), comment(5)] } })
    await flushPromises()
    await new Promise((done) => setTimeout(done, 0))
    await flushPromises()

    expect(editInput().exists()).toBe(true)
    expect(editValue()).toBe('고치는 중')
  })

  it('다시 읽은 목록에서 내 댓글이 아니게 되거나 사라지면 입력창을 닫는다', async () => {
    await render()
    await startEdit()
    comments = [comment(1, { isOwner: false }), comments[1]!]
    await queries.invalidateQueries()
    await flushPromises()
    expect(editInput().exists()).toBe(false)

    comments = [comment(1)]
    await queries.invalidateQueries()
    await flushPromises()
    await startEdit()
    comments = []
    await queries.invalidateQueries()
    await flushPromises()
    expect(editInput().exists()).toBe(false)
  })

  it('다른 글로 바뀌면 입력창을 닫는다', async () => {
    await render()
    await startEdit()
    await router.push('/community/8')
    await flushPromises()

    expect(editInput().exists()).toBe(false)
  })

  it('저장 중 떠났다가 응답 전에 같은 글로 돌아와도 앞 요청의 안내와 이동을 새 방문에 적용하지 않는다', async () => {
    let reject!: (error: unknown) => void
    vi.spyOn(http, 'patch').mockReturnValue(new Promise((_, fail) => (reject = fail)) as never)
    await render()
    await startEdit()
    await save()
    await router.push('/elsewhere')
    await router.push('/community/7')
    await flushPromises()
    reject(new ApiError(404, 'POST_NOT_FOUND', []))
    await flushPromises()

    expect(mockToast.show).not.toHaveBeenCalled()
    expect(router.currentRoute.value.path).toBe('/community/7')
  })

  it('저장 중 다른 글로 갔다가 응답 전에 같은 글로 돌아와도 앞 요청의 안내를 새 방문에 적용하지 않는다', async () => {
    let reject!: (error: unknown) => void
    vi.spyOn(http, 'patch').mockReturnValue(new Promise((_, fail) => (reject = fail)) as never)
    await render()
    await startEdit()
    await save()
    await router.push('/community/8')
    await flushPromises()
    await router.push('/community/7')
    await flushPromises()
    reject(new ApiError(403, 'FORBIDDEN', []))
    await flushPromises()

    expect(mockToast.show).not.toHaveBeenCalled()
  })

  it('저장 중 화면을 떠나면 늦게 온 실패를 안내하지 않는다', async () => {
    let reject!: (error: unknown) => void
    vi.spyOn(http, 'patch').mockReturnValue(new Promise((_, fail) => (reject = fail)) as never)
    await render()
    await startEdit()
    await save()
    await router.push('/elsewhere')
    await flushPromises()
    reject(new ApiError(404, 'POST_NOT_FOUND', []))
    await flushPromises()

    expect(mockToast.show).not.toHaveBeenCalled()
    expect(router.currentRoute.value.path).toBe('/elsewhere')
  })
})
