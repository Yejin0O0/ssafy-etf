import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { onlineManager, QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import { useAuthStore } from '@/features/auth'
import { ApiError, http, NetworkError } from '@/shared/api'
import PostEditPage from './PostEditPage.vue'

// MVP-C04 게시글 수정
const FAILED = '게시글 수정에 실패했어요. 다시 시도해 주세요.'
const TAG_NOT_SELECTABLE = '이 ETF는 태그로 고를 수 없어요. 다른 ETF를 고르거나 태그를 빼 주세요.'
const mockToast = vi.hoisted(() => ({ show: vi.fn<(message: string) => void>() }))
vi.mock('@/shared/composables/useToast', () => ({ useToast: () => mockToast }))

const post = (overrides: Record<string, unknown> = {}) => ({
  id: 7,
  title: '원래 제목',
  content: '원래 본문',
  authorNickname: '테스트회원',
  characterType: null,
  createdAt: '2026-12-13T09:00:00+09:00',
  updatedAt: null,
  isOwner: true,
  commentCount: 0,
  etfTicker: '000009',
  etfIsDelisted: true,
  ...overrides,
})
const etf = (ticker: string, name: string) => ({
  ticker,
  name,
  assetClass: 'STOCK' as const,
  region: 'KR' as const,
  yieldMultiple: 1,
  shortTermCash: false,
  riskLevel: 3,
  totalFee: 0.0005,
  netAssets: 1,
  closePrice: 1,
  changeRate: 0,
  tradeValue: 1,
  stale: false,
  missingReasons: {},
  matchType: 'CONTAINS' as const,
})

let wrapper: VueWrapper
let router: Router
let queries: QueryClient
let current = post()
beforeEach(() => {
  setActivePinia(createPinia())
  useAuthStore().setAccessToken('access')
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  current = post()
  vi.spyOn(http, 'get').mockImplementation(async (url: string) => {
    if (url === '/api/v1/posts/7') return { data: current }
    return {
      data: {
        items: [etf('000001', '테스트ETF 1호'), etf('000002', '테스트ETF 2호')],
        baseDate: '2026-12-04',
        page: { number: 0, size: 5, hasNext: false, totalCount: 2 },
      },
    }
  })
})
afterEach(() => {
  wrapper?.unmount()
  queries.clear()
  vi.restoreAllMocks()
  mockToast.show.mockReset()
  document.body.innerHTML = ''
})

const Detail = { template: '<div data-detail>상세</div>' }
async function render() {
  router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/community', component: { template: '<div>목록</div>' } },
      { path: '/community/:postId', component: Detail },
      { path: '/community/:postId/edit', component: PostEditPage },
    ],
  })
  await router.push('/community/7')
  await router.push('/community/7/edit')
  wrapper = mount(
    { template: '<RouterView />' },
    {
      global: { plugins: [router, [VueQueryPlugin, { queryClient: queries }]] },
      attachTo: document.body,
    },
  )
  await flushPromises()
}

const titleInput = () => wrapper.get('input[name="title"]')
const contentInput = () => wrapper.get('textarea[name="content"]')
const submitButton = () => wrapper.get('button[type="submit"]')
const fieldValues = () => ({
  title: (titleInput().element as HTMLInputElement).value,
  content: (contentInput().element as HTMLTextAreaElement).value,
})
async function fill(title: string, content: string) {
  await titleInput().setValue(title)
  await contentInput().setValue(content)
}
async function submit() {
  await wrapper.get('main form').trigger('submit')
  await flushPromises()
}
async function pickTag(index: number) {
  const input = wrapper.get('main input[role="combobox"]')
  await input.trigger('focus')
  await input.setValue('테스트')
  await flushPromises()
  await wrapper.findAll('main [role="option"]')[index]!.trigger('mousedown')
  await flushPromises()
}

describe('PostEditPage 들어오기', () => {
  it('작성자 본인에게 기존 제목·본문과 상장폐지 배지가 붙은 기존 태그를 채워 보여준다', async () => {
    await render()
    expect(fieldValues()).toEqual({ title: '원래 제목', content: '원래 본문' })
    const tag = wrapper.get('[data-etf-tag]')
    expect(tag.text()).toContain('000009')
    expect(tag.text()).toContain('상장폐지')
  })

  it('본인이 아닌 회원은 글 상세로 보낸다', async () => {
    current = post({ isOwner: false })
    await render()
    expect(router.currentRoute.value.path).toBe('/community/7')
  })

  it('캐시에 남은 본인 글 표시(isOwner)는 믿지 않고 새로 읽은 값으로 판단한다', async () => {
    queries.setQueryData(['community', 'detail', 7], post({ isOwner: true }))
    current = post({ isOwner: false })
    await render()
    expect(router.currentRoute.value.path).toBe('/community/7')
  })

  it('채운 뒤 다시 읽다 실패해도 쓰던 폼을 그대로 둔다', async () => {
    await render()
    await fill('쓰던 제목', '쓰던 본문')
    vi.mocked(http.get).mockRejectedValue(new ApiError(500, 'INTERNAL_ERROR', []))
    await queries.refetchQueries({ queryKey: ['community', 'detail', 7] })
    await flushPromises()
    expect(fieldValues()).toEqual({ title: '쓰던 제목', content: '쓰던 본문' })
  })

  it('다른 글 수정 주소로 이동하면 캐시가 있어도 새로 읽은 뒤 그 글의 입력으로 저장한다', async () => {
    const nextPost = post({
      id: 8,
      title: '다른 글 제목',
      content: '다른 글 본문',
      etfTicker: null,
    })
    let resolve!: (response: { data: typeof nextPost }) => void
    const pending = new Promise<{ data: typeof nextPost }>((r) => (resolve = r))
    queries.setQueryData(['community', 'detail', 8], post({ id: 8, title: '캐시 제목' }))
    vi.mocked(http.get).mockImplementation(async (url: string) =>
      url === '/api/v1/posts/8' ? pending : { data: current },
    )
    const patch = vi.spyOn(http, 'patch').mockResolvedValue({ data: nextPost })
    await render()
    await fill('첫 글의 초안', '첫 글의 내용')

    await router.push('/community/8/edit')
    await flushPromises()
    expect(wrapper.find('main form').exists()).toBe(false)
    resolve({ data: nextPost })
    await flushPromises()

    expect(fieldValues()).toEqual({ title: nextPost.title, content: nextPost.content })
    await submit()
    expect(patch).toHaveBeenCalledWith('/api/v1/posts/8', {
      title: nextPost.title,
      content: nextPost.content,
      etfTicker: null,
    })
  })

  it('없거나 삭제된 글이면 찾을 수 없다고 알리고 목록으로 보낸다', async () => {
    vi.mocked(http.get).mockRejectedValue(new ApiError(404, 'POST_NOT_FOUND', []))
    await render()
    expect(mockToast.show).toHaveBeenCalledWith('찾을 수 없는 글이에요')
    expect(router.currentRoute.value.path).toBe('/community')
  })
})

describe('PostEditPage 입력 검사 (작성과 같은 규칙)', () => {
  it('앞뒤 공백을 빼면 빈 제목·본문은 저장 요청을 보내지 않는다', async () => {
    const patch = vi.spyOn(http, 'patch')
    await render()
    await fill(' 　', '\r\n ')
    await submit()
    expect(patch).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('제목을 입력해 주세요.')
    expect(wrapper.text()).toContain('본문을 입력해 주세요.')
  })

  it('제목 가44+👨‍👩‍👧‍👦는 51자로 막고, 가49+😀는 50자로 보낸다', async () => {
    const patch = vi.spyOn(http, 'patch').mockResolvedValue({ data: post() })
    await render()
    await fill('가'.repeat(44) + '👨‍👩‍👧‍👦', '본문')
    await submit()
    expect(patch).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('제목은 50자까지 쓸 수 있어요.')
    await fill('가'.repeat(49) + '😀', '본문')
    await submit()
    expect(patch).toHaveBeenCalledTimes(1)
  })

  it('정리한 값을 보낸다: CRLF는 LF로, 앞뒤 White_Space는 빼고 가운데 줄바꿈은 둔다', async () => {
    const patch = vi.spyOn(http, 'patch').mockResolvedValue({ data: post() })
    await render()
    await fill('  새 제목 \u0085', '\r\n가\r\n\r\n나\r ')
    await submit()
    expect(patch).toHaveBeenCalledWith('/api/v1/posts/7', {
      title: '새 제목',
      content: '가\n\n나',
      etfTicker: '000009',
    })
  })
})

describe('PostEditPage 태그', () => {
  it('저장 응답을 기다리며 바꾼 태그에는 이전 태그의 오류를 표시하지 않는다', async () => {
    let reject!: (error: ApiError) => void
    const pending = new Promise<never>((_, fail) => (reject = fail))
    vi.spyOn(http, 'patch').mockReturnValue(pending)
    await render()
    await pickTag(0)
    await submit()
    await pickTag(1)
    reject(
      new ApiError(400, 'INVALID_INPUT', [
        { field: 'etfTicker', code: 'ETF_NOT_SELECTABLE', reason: '고를 수 없음' },
      ]),
    )
    await flushPromises()
    expect(wrapper.get('[data-etf-tag]').text()).toContain('테스트ETF 2호')
    expect(wrapper.text()).not.toContain(TAG_NOT_SELECTABLE)
    expect(wrapper.text()).toContain(FAILED)
  })

  it('상장폐지된 기존 태그는 그대로 두고 저장할 수 있다', async () => {
    const patch = vi.spyOn(http, 'patch').mockResolvedValue({ data: post() })
    await render()
    await submit()
    expect(patch).toHaveBeenCalledWith('/api/v1/posts/7', {
      title: '원래 제목',
      content: '원래 본문',
      etfTicker: '000009',
    })
  })

  it('기존 태그를 빼면 태그 없이 저장한다', async () => {
    const patch = vi.spyOn(http, 'patch').mockResolvedValue({ data: post() })
    await render()
    await wrapper.get('[data-etf-tag] button').trigger('click')
    await submit()
    expect(patch).toHaveBeenCalledWith(
      '/api/v1/posts/7',
      expect.objectContaining({ etfTicker: null }),
    )
  })

  it('다른 ETF를 고르면 태그를 바꾸고 제목·본문은 그대로다', async () => {
    const patch = vi.spyOn(http, 'patch').mockResolvedValue({ data: post() })
    await render()
    await fill('새 제목', '새 본문')
    await pickTag(1)
    expect(fieldValues()).toEqual({ title: '새 제목', content: '새 본문' })
    await submit()
    expect(patch).toHaveBeenCalledWith('/api/v1/posts/7', {
      title: '새 제목',
      content: '새 본문',
      etfTicker: '000002',
    })
  })

  it('새 태그가 거절되면 일반 실패 문구 대신 태그 안내를 보여주고, 태그를 다시 고르면 안내가 사라진다', async () => {
    vi.spyOn(http, 'patch').mockRejectedValue(
      new ApiError(400, 'INVALID_INPUT', [
        { field: 'etfTicker', code: 'ETF_NOT_SELECTABLE', reason: '고를 수 없음' },
      ]),
    )
    await render()
    await fill('새 제목', '새 본문')
    await pickTag(0)
    await submit()
    expect(wrapper.text()).toContain(TAG_NOT_SELECTABLE)
    expect(wrapper.text()).not.toContain(FAILED)
    expect(fieldValues()).toEqual({ title: '새 제목', content: '새 본문' })
    expect(wrapper.get('[data-etf-tag]').text()).toContain('테스트ETF 1호')
    await pickTag(1)
    expect(wrapper.text()).not.toContain(TAG_NOT_SELECTABLE)
  })

  it.each([
    ['다른 ETF로 바꾸면', () => pickTag(1)],
    ['태그를 빼면', () => wrapper.get('[data-etf-tag] button').trigger('click')],
  ])(
    '태그 A로 저장한 뒤 응답 전에 %s, A가 거절돼도 태그 안내 대신 일반 실패 문구를 보여준다',
    async (_, change) => {
      let reject!: (error: unknown) => void
      vi.spyOn(http, 'patch').mockReturnValue(
        new Promise((_, r) => (reject = r)) as ReturnType<typeof http.patch>,
      )
      await render()
      await pickTag(0)
      await submit()
      await change()
      reject(
        new ApiError(400, 'INVALID_INPUT', [
          { field: 'etfTicker', code: 'ETF_NOT_SELECTABLE', reason: '고를 수 없음' },
        ]),
      )
      await flushPromises()
      expect(wrapper.text()).not.toContain(TAG_NOT_SELECTABLE)
      expect(wrapper.text()).toContain(FAILED)
    },
  )
})

describe('PostEditPage 저장', () => {
  it('저장 전에 시작한 상세 조회가 늦게 끝나도 저장한 내용을 유지한다', async () => {
    const saved = post({ title: '저장한 제목' })
    vi.spyOn(http, 'patch').mockResolvedValue({ data: saved })
    await render()
    const queryKey = ['community', 'detail', 7]
    let finishRead!: (result: ReturnType<typeof post>) => void
    const oldRead = new Promise<ReturnType<typeof post>>((resolve) => (finishRead = resolve))
    const fetching = queries.fetchQuery({ queryKey, queryFn: () => oldRead }).catch(() => undefined)

    await fill('저장한 제목', '원래 본문')
    await submit()
    expect(queries.getQueryData(queryKey)).toMatchObject({ title: saved.title })
    finishRead(current)
    await fetching
    await flushPromises()

    expect(queries.getQueryData(queryKey)).toMatchObject({ title: saved.title })
  })

  it.each(['성공', '실패'])(
    '다른 글로 이동한 뒤 이전 저장의 %s 응답이 도착해도 현재 폼을 유지한다',
    async (result) => {
      const nextPost = post({ id: 8, title: '다른 글 제목' })
      vi.mocked(http.get).mockImplementation(async (url: string) => ({
        data: url === '/api/v1/posts/8' ? nextPost : current,
      }))
      let resolve!: (value: { data: ReturnType<typeof post> }) => void
      let reject!: (error: ApiError) => void
      const pending = new Promise<{ data: ReturnType<typeof post> }>((ok, fail) => {
        resolve = ok
        reject = fail
      })
      const patch = vi.spyOn(http, 'patch').mockReturnValue(pending)
      await render()
      await submit()
      expect(patch).toHaveBeenCalledWith('/api/v1/posts/7', expect.anything())

      await router.push('/community/8/edit')
      await flushPromises()
      expect(submitButton().attributes('disabled')).toBeUndefined()
      await fill('다른 글의 초안', '다른 글의 내용')
      if (result === '성공') resolve({ data: current })
      else reject(new ApiError(404, 'POST_NOT_FOUND', []))
      await flushPromises()

      expect(router.currentRoute.value.path).toBe('/community/8/edit')
      expect(fieldValues()).toEqual({ title: '다른 글의 초안', content: '다른 글의 내용' })
      expect(mockToast.show).not.toHaveBeenCalled()
    },
  )

  it('저장 요청 중에는 버튼이 비활성이라 연속으로 눌러도 요청은 한 번이다', async () => {
    let resolve!: (value: { data: ReturnType<typeof post> }) => void
    const patch = vi
      .spyOn(http, 'patch')
      .mockReturnValue(new Promise((r) => (resolve = r)) as ReturnType<typeof http.patch>)
    await render()
    await submit()
    expect(submitButton().attributes('disabled')).toBeDefined()
    await submit()
    expect(patch).toHaveBeenCalledTimes(1)
    resolve({ data: post() })
    await flushPromises()
  })

  it('성공하면 상세로 가고, 뒤로 가면 수정 화면이 아니라 그 전 화면이다', async () => {
    vi.spyOn(http, 'patch').mockResolvedValue({
      data: post({ title: '새 제목', updatedAt: '2026-12-14T09:00:00+09:00' }),
    })
    await render()
    await fill('새 제목', '원래 본문')
    await submit()
    expect(router.currentRoute.value.path).toBe('/community/7')
    // 상세는 수정된 글(updatedAt → '(수정됨)')을 바로 보여준다
    expect(queries.getQueryData(['community', 'detail', 7])).toMatchObject({
      title: '새 제목',
      updatedAt: '2026-12-14T09:00:00+09:00',
    })
    router.back()
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/community/7')
  })

  it.each([
    ['서버 오류', new ApiError(500, 'INTERNAL_ERROR', [])],
    ['응답 없음(시간 초과)', new NetworkError('timeout')],
    ['연결 끊김', new NetworkError('offline')],
  ])('%s면 입력을 그대로 두고 버튼을 다시 켜며 실패 문구를 보여준다', async (_, error) => {
    vi.spyOn(http, 'patch').mockRejectedValue(error)
    await render()
    await fill('새 제목', '새 본문')
    await submit()
    expect(wrapper.text()).toContain(FAILED)
    expect(fieldValues()).toEqual({ title: '새 제목', content: '새 본문' })
    expect(submitButton().attributes('disabled')).toBeUndefined()
    expect(router.currentRoute.value.path).toBe('/community/7/edit')
  })

  it('오프라인 저장은 보류하지 않고 실패 처리해 다시 저장할 수 있다', async () => {
    const patch = vi.spyOn(http, 'patch').mockRejectedValue(new NetworkError('offline'))
    await render()
    await fill('새 제목', '새 본문')
    const wasOnline = onlineManager.isOnline()
    onlineManager.setOnline(false)
    try {
      await submit()
      expect(patch).toHaveBeenCalledTimes(1)
      expect(wrapper.text()).toContain(FAILED)
      expect(fieldValues()).toEqual({ title: '새 제목', content: '새 본문' })
      expect(submitButton().attributes('disabled')).toBeUndefined()
    } finally {
      onlineManager.setOnline(wasOnline)
    }
    await flushPromises()
    expect(patch).toHaveBeenCalledTimes(1)
  })

  it('저장이 403(본인 글 아님)이면 실패 문구로 다시 누르게 두지 않고 글 화면으로 보낸다', async () => {
    vi.spyOn(http, 'patch').mockRejectedValue(new ApiError(403, 'FORBIDDEN', []))
    await render()
    await submit()
    expect(router.currentRoute.value.path).toBe('/community/7')
    expect(wrapper.text()).not.toContain(FAILED)
  })

  it('저장 중 글이 삭제돼 404면 찾을 수 없다고 알리고 목록으로 보낸다', async () => {
    vi.spyOn(http, 'patch').mockRejectedValue(new ApiError(404, 'POST_NOT_FOUND', []))
    await render()
    await submit()
    expect(mockToast.show).toHaveBeenCalledWith('찾을 수 없는 글이에요')
    expect(router.currentRoute.value.path).toBe('/community')
  })
})
