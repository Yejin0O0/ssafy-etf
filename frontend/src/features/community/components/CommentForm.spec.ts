import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { onlineManager, QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import { useAuthStore } from '@/features/auth'
import PostDetailPage from '@/pages/PostDetailPage.vue'
import { ApiError, http, NetworkError } from '@/shared/api'
import CommentForm from './CommentForm.vue'
import CommentList from './CommentList.vue'
import type { CommentItem, PostDetailItem } from '../api/communityApi'
import { communityKeys } from '../api/communityKeys'

// MVP-C07 댓글 작성. 목록과 함께 띄워 등록 뒤 목록·댓글 수가 바뀌는지 본다
const FAILED = '댓글 등록에 실패했어요. 다시 시도해 주세요.'
const mockToast = vi.hoisted(() => ({ show: vi.fn<(message: string) => void>() }))
vi.mock('@/shared/composables/useToast', () => ({ useToast: () => mockToast }))

const comment = (id: number, content: string): CommentItem => ({
  id,
  content,
  authorNickname: '테스트회원',
  characterType: null,
  createdAt: '2026-12-14T09:00:00+09:00',
  updatedAt: null,
  isOwner: true,
})

let wrapper: VueWrapper
let router: Router
let queries: QueryClient
let comments: CommentItem[]
beforeEach(() => {
  setActivePinia(createPinia())
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  comments = [comment(1, '먼저 쓴 댓글')]
  vi.spyOn(http, 'get').mockImplementation(async () => ({ data: { items: [...comments] } }))
})
afterEach(() => {
  wrapper?.unmount()
  queries.clear()
  vi.restoreAllMocks()
  mockToast.show.mockReset()
  document.body.innerHTML = ''
})

async function render({ loggedIn = true, useDetailPage = false } = {}) {
  if (loggedIn) useAuthStore().setAccessToken('access')
  router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/community', component: { template: '<div>목록</div>' } },
      {
        path: '/community/:postId',
        component: useDetailPage
          ? PostDetailPage
          : {
              components: { CommentList, CommentForm },
              template: '<div><CommentList :post-id="7" /><CommentForm :post-id="7" /></div>',
            },
      },
      { path: '/login', component: { template: '<div>로그인</div>' } },
    ],
  })
  await router.push('/community')
  await router.push('/community/7')
  wrapper = mount(
    { template: '<RouterView />' },
    {
      global: { plugins: [router, [VueQueryPlugin, { queryClient: queries }]] },
      attachTo: document.body,
    },
  )
  await flushPromises()
}

const textarea = () => wrapper.get('textarea[name="comment"]')
const submitButton = () => wrapper.get('[data-testid="comment-submit"]')
const value = () => (textarea().element as HTMLTextAreaElement).value
const shown = () => wrapper.findAll('[data-testid="comment"]').map((li) => li.find('p').text())
async function write(text: string) {
  await textarea().setValue(text)
}
async function submit() {
  await wrapper.get('[data-testid="comment-form"]').trigger('submit')
  await flushPromises()
}

describe('PostDetailPage에서 다른 글로 이동', () => {
  beforeEach(() => {
    for (const id of [7, 8]) {
      queries.setQueryData<PostDetailItem>(communityKeys.detail(id), {
        id,
        title: `테스트 글 ${id}`,
        content: '테스트 본문',
        authorNickname: '테스트회원',
        characterType: null,
        createdAt: '2026-12-14T09:00:00+09:00',
        updatedAt: null,
        isOwner: true,
        commentCount: 0,
        etfTicker: null,
        etfIsDelisted: null,
      })
    }
    vi.mocked(http.get).mockImplementation(async (url: string) => {
      if (url === '/api/v1/posts/7') return { data: queries.getQueryData(communityKeys.detail(7)) }
      if (url === '/api/v1/posts/8') return { data: queries.getQueryData(communityKeys.detail(8)) }
      return { data: { items: [] } }
    })
  })

  async function openCachedPost() {
    await router.push('/community/8')
    await flushPromises()
    expect(wrapper.get('h1').text()).toBe('테스트 글 8')
  }

  it('캐시된 다른 글로 이동하면 이전 초안을 지우고 새로 입력한 댓글만 보낸다', async () => {
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: comment(2, '둘째 글 댓글') })
    await render({ useDetailPage: true })
    await write('첫 글에만 쓸 초안')

    await openCachedPost()
    expect(value()).toBe('')
    await submit()
    expect(post).not.toHaveBeenCalled()
    await write('둘째 글 댓글')
    await submit()
    expect(post).toHaveBeenCalledExactlyOnceWith('/api/v1/posts/8/comments', {
      content: '둘째 글 댓글',
    })
  })

  it.each(['성공', '삭제 오류'])(
    '첫 글 등록의 늦은 %s 응답이 둘째 글의 화면과 초안에 영향을 주지 않는다',
    async (result) => {
      let resolve!: (response: { data: CommentItem }) => void
      let reject!: (error: ApiError) => void
      const pending = new Promise<{ data: CommentItem }>((ok, fail) => {
        resolve = ok
        reject = fail
      })
      const post = vi.spyOn(http, 'post').mockReturnValue(pending)
      await render({ useDetailPage: true })
      await write('첫 글 댓글')
      await submit()
      expect(post).toHaveBeenCalledExactlyOnceWith('/api/v1/posts/7/comments', {
        content: '첫 글 댓글',
      })

      await openCachedPost()
      expect(submitButton().attributes('disabled')).toBeUndefined()
      await write('둘째 글 초안')
      if (result === '성공') resolve({ data: comment(2, '첫 글 댓글') })
      else reject(new ApiError(404, 'POST_NOT_FOUND', []))
      await flushPromises()

      expect(router.currentRoute.value.path).toBe('/community/8')
      expect(value()).toBe('둘째 글 초안')
      expect(mockToast.show).not.toHaveBeenCalled()
    },
  )
})

describe('CommentForm 비회원', () => {
  it('입력창 대신 로그인하고 댓글 남기기를 보여주고, 누르면 같은 글로 돌아오는 로그인 화면으로 간다', async () => {
    await render({ loggedIn: false })
    expect(wrapper.find('textarea[name="comment"]').exists()).toBe(false)
    await wrapper.get('[data-testid="comment-login"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.returnTo).toBe('/community/7')
  })
})

describe('CommentForm 입력 검사', () => {
  it('앞뒤 공백을 빼면 빈 댓글은 보내지 않고 입력하라고 안내한다', async () => {
    const post = vi.spyOn(http, 'post')
    await render()
    await write(' \r\n　')
    await submit()
    expect(post).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('댓글을 입력해 주세요.')
  })

  it('가249+줄바꿈+나250(500자)은 보내고, 나를 하나 더한 501자는 막는다', async () => {
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: comment(2, '댓글') })
    await render()
    await write('가'.repeat(249) + '\r\n' + '나'.repeat(251))
    await submit()
    expect(post).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('댓글은 500자까지 쓸 수 있어요.')
    await write('가'.repeat(249) + '\r\n' + '나'.repeat(250))
    await submit()
    expect(post).toHaveBeenCalledTimes(1)
  })

  it('글자 수는 정리한 뒤의 코드 포인트로 보여준다: 👨‍👩‍👧‍👦는 7자, 끝 공백은 세지 않는다', async () => {
    await render()
    await write('👨‍👩‍👧‍👦😀  ')
    expect(wrapper.get('[data-count="comment"]').text()).toBe('8/500')
  })

  it('정리한 값을 보낸다: CRLF·CR은 LF로, 앞뒤 White_Space는 빼고 가운데 줄바꿈은 둔다', async () => {
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: comment(2, '가\n\n나') })
    await render()
    await write(' \r\n가\r\n\r나 　')
    await submit()
    expect(post).toHaveBeenCalledWith('/api/v1/posts/7/comments', { content: '가\n\n나' })
  })
})

describe('CommentForm 등록', () => {
  it('등록 중에는 버튼이 비활성이라 연속으로 눌러도 요청은 한 번이다', async () => {
    let resolve!: (v: { data: CommentItem }) => void
    const post = vi
      .spyOn(http, 'post')
      .mockReturnValue(new Promise((r) => (resolve = r)) as ReturnType<typeof http.post>)
    await render()
    await write('댓글')
    await submit()
    expect(submitButton().attributes('disabled')).toBeDefined()
    // 등록 중에 더 쓴 내용이 성공 뒤 함께 지워지지 않게 입력도 막는다
    expect(textarea().attributes('readonly')).toBeDefined()
    await submit()
    expect(post).toHaveBeenCalledTimes(1)
    resolve({ data: comment(2, '댓글') })
    await flushPromises()
  })

  it('성공하면 입력을 비우고, 새 댓글이 목록 맨 끝에 나타나며 댓글 수가 1 늘어난다', async () => {
    vi.spyOn(http, 'post').mockImplementation(async () => {
      comments.push(comment(2, '새 댓글'))
      return { data: comments[1] }
    })
    await render()
    expect(wrapper.get('[data-testid="comment-count"]').text()).toBe('1')
    await write('새 댓글')
    await submit()
    expect(value()).toBe('')
    expect(shown()).toEqual(['먼저 쓴 댓글', '새 댓글'])
    expect(wrapper.get('[data-testid="comment-count"]').text()).toBe('2')
  })

  it.each([
    ['서버 오류', new ApiError(500, 'INTERNAL_ERROR', [])],
    ['응답 없음(시간 초과)', new NetworkError('timeout')],
    ['연결 끊김', new NetworkError('offline')],
  ])('%s면 입력을 그대로 두고 버튼을 다시 켜며 실패 문구를 보여준다', async (_, error) => {
    vi.spyOn(http, 'post').mockRejectedValue(error)
    await render()
    await write('남길 댓글')
    await submit()
    expect(wrapper.text()).toContain(FAILED)
    expect(value()).toBe('남길 댓글')
    expect(submitButton().attributes('disabled')).toBeUndefined()
  })

  it('그사이 탈퇴한 계정(MEMBER_NOT_FOUND)이면 다시 시도하라는 문구 대신 다시 로그인하라고 안내한다', async () => {
    vi.spyOn(http, 'post').mockRejectedValue(new ApiError(404, 'MEMBER_NOT_FOUND', []))
    await render()
    await write('남길 댓글')
    await submit()
    expect(wrapper.text()).toContain('회원 정보를 찾을 수 없어요. 다시 로그인해 주세요.')
    expect(wrapper.text()).not.toContain(FAILED)
  })

  it('실패 문구는 다시 등록할 때 지운다', async () => {
    vi.spyOn(http, 'post')
      .mockRejectedValueOnce(new NetworkError('timeout'))
      .mockResolvedValueOnce({ data: comment(2, '남길 댓글') })
    await render()
    await write('남길 댓글')
    await submit()
    await submit()
    expect(wrapper.text()).not.toContain(FAILED)
  })

  it('삭제된 글이라 404면 찾을 수 없다고 알리고 목록으로 가며, 쓰던 내용은 이어가지 않는다', async () => {
    vi.spyOn(http, 'post').mockRejectedValue(new ApiError(404, 'POST_NOT_FOUND', []))
    await render()
    await write('남길 댓글')
    await submit()
    expect(mockToast.show).toHaveBeenCalledWith('찾을 수 없는 글이에요')
    expect(router.currentRoute.value.path).toBe('/community')
  })
})

describe('CommentForm 연결·재조회', () => {
  afterEach(() => onlineManager.setOnline(true))

  it('오프라인에서 등록해도 기다리지 않고 실패 문구를 보여주며, 입력을 두고 다시 누를 수 있다', async () => {
    const post = vi.spyOn(http, 'post').mockRejectedValue(new NetworkError('offline'))
    await render()
    onlineManager.setOnline(false)
    await write('오프라인 댓글')
    await submit()
    expect(post).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain(FAILED)
    expect(value()).toBe('오프라인 댓글')
    expect(textarea().attributes('readonly')).toBeUndefined()
    expect(submitButton().attributes('disabled')).toBeUndefined()
  })

  it('등록이 성공하면 댓글 목록 재조회가 끝나기 전에도 입력을 비우고 다시 쓸 수 있다', async () => {
    vi.spyOn(http, 'post').mockResolvedValue({ data: comment(2, '새 댓글') })
    await render()
    vi.mocked(http.get).mockReturnValue(new Promise(() => {}) as ReturnType<typeof http.get>)
    await write('새 댓글')
    await submit()
    expect(value()).toBe('')
    expect(textarea().attributes('readonly')).toBeUndefined()
  })

  it('상세에서 쓰던 댓글은 글 다시 읽기가 실패해도 지우지 않는다', async () => {
    queries.setQueryData<PostDetailItem>(communityKeys.detail(7), {
      id: 7,
      title: '테스트 글 7',
      content: '테스트 본문',
      authorNickname: '테스트회원',
      characterType: null,
      createdAt: '2026-12-14T09:00:00+09:00',
      updatedAt: null,
      isOwner: false,
      commentCount: 1,
      etfTicker: null,
      etfIsDelisted: null,
    })
    await render({ useDetailPage: true })
    await write('쓰던 초안')
    vi.mocked(http.get).mockImplementation(async (url: string) => {
      if (url === '/api/v1/posts/7') throw new NetworkError('timeout')
      return { data: { items: [...comments] } }
    })
    await queries.refetchQueries({ queryKey: communityKeys.detail(7), exact: true })
    await flushPromises()
    expect(value()).toBe('쓰던 초안')
  })
})

describe('CommentForm 등록 응답 반영', () => {
  it('등록한 댓글을 응답으로 바로 목록에 넣어, 다시 읽기가 끝나지 않아도 보이고 개수도 늘어난다', async () => {
    vi.spyOn(http, 'post').mockResolvedValue({ data: comment(2, '새 댓글') })
    await render()
    vi.mocked(http.get).mockReturnValue(new Promise(() => {}) as ReturnType<typeof http.get>)
    await write('새 댓글')
    await submit()
    expect(shown()).toEqual(['먼저 쓴 댓글', '새 댓글'])
    expect(wrapper.get('[data-testid="comment-count"]').text()).toBe('2')
  })

  it('등록 뒤 댓글 다시 읽기가 실패해도 오류 화면 대신 목록(새 댓글 포함)을 그대로 둔다', async () => {
    vi.spyOn(http, 'post').mockResolvedValue({ data: comment(2, '새 댓글') })
    await render()
    vi.mocked(http.get).mockRejectedValue(new NetworkError('timeout'))
    await write('새 댓글')
    await submit()
    await flushPromises()
    expect(shown()).toEqual(['먼저 쓴 댓글', '새 댓글'])
  })
})
