import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { onlineManager, QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import { useAuthStore } from '@/features/auth'
import { ApiError, http, NetworkError } from '@/shared/api'
import PostCreatePage from './PostCreatePage.vue'

// MVP-C03 게시글 작성
const FAILED = '게시글 등록에 실패했어요. 다시 시도해 주세요.'
const created = {
  id: 7,
  title: '제목',
  content: '본문',
  authorNickname: '테스트회원',
  characterType: null,
  createdAt: '2026-12-13T09:00:00+09:00',
  updatedAt: null,
  isOwner: true,
  commentCount: 0,
  etfTicker: null,
  etfIsDelisted: null,
}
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
beforeEach(() => {
  setActivePinia(createPinia())
  useAuthStore().setAccessToken('access')
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  vi.spyOn(http, 'get').mockResolvedValue({
    data: {
      items: [etf('000001', '테스트ETF 1호'), etf('000002', '테스트ETF 2호')],
      baseDate: '2026-12-04',
      page: { number: 0, size: 5, hasNext: false, totalCount: 2 },
    },
  })
})
afterEach(() => {
  wrapper?.unmount()
  queries.clear()
  vi.restoreAllMocks()
  document.body.innerHTML = ''
})

async function render() {
  router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/community', component: { template: '<div />' } },
      { path: '/community/new', component: PostCreatePage },
      { path: '/community/:postId', component: { template: '<div>상세</div>' } },
    ],
  })
  await router.push('/community')
  await router.push('/community/new')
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
const fieldValues = () => ({
  title: (titleInput().element as HTMLInputElement).value,
  content: (contentInput().element as HTMLTextAreaElement).value,
})

describe('PostCreatePage 입력 검사', () => {
  it('앞뒤 공백을 빼면 빈 제목·본문은 등록 요청을 보내지 않고 입력하라고 안내한다', async () => {
    const post = vi.spyOn(http, 'post')
    await render()
    await fill(' 　', '\r\n ')
    await submit()
    expect(post).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('제목을 입력해 주세요.')
    expect(wrapper.text()).toContain('본문을 입력해 주세요.')
  })

  it('51자 제목(가50+😀)과 2,001자 본문은 등록 요청을 보내지 않고 길이를 안내한다', async () => {
    const post = vi.spyOn(http, 'post')
    await render()
    await fill('가'.repeat(50) + '😀', '가'.repeat(2001))
    await submit()
    expect(post).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('제목은 50자까지 쓸 수 있어요.')
    expect(wrapper.text()).toContain('본문은 2,000자까지 쓸 수 있어요.')
  })

  it('글자 수는 정리한 뒤의 코드 포인트로 보여준다: 끝 공백은 세지 않고 가49+😀는 50자다', async () => {
    await render()
    await fill('가'.repeat(49) + '😀   ', '가\r\n나  ')
    expect(wrapper.get('[data-count="title"]').text()).toBe('50/50')
    expect(wrapper.get('[data-count="content"]').text()).toBe('3/2,000')
  })

  it('정리한 값을 보낸다: CRLF는 LF로, 앞뒤 White_Space는 빼고 가운데 공백·줄바꿈은 둔다', async () => {
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: created })
    await render()
    await fill('  제목 \u0085', '\r\n가  나\r\n\r\n다\r ')
    await submit()
    expect(post).toHaveBeenCalledWith('/api/v1/posts', {
      title: '제목',
      content: '가  나\n\n다',
      etfTicker: null,
    })
  })
})

describe('PostCreatePage 태그', () => {
  it('태그 없이 등록할 수 있다', async () => {
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: created })
    await render()
    await fill('제목', '본문')
    await submit()
    expect(post).toHaveBeenCalledWith('/api/v1/posts', {
      title: '제목',
      content: '본문',
      etfTicker: null,
    })
  })

  it('태그를 고르고 바꿔도 제목·본문은 그대로이고, 마지막에 고른 종목코드를 보낸다', async () => {
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: created })
    await render()
    await fill('제목', '본문')
    await pickTag(0)
    await pickTag(1)
    expect(fieldValues()).toEqual({ title: '제목', content: '본문' })
    await submit()
    expect(post).toHaveBeenCalledWith('/api/v1/posts', {
      title: '제목',
      content: '본문',
      etfTicker: '000002',
    })
  })

  it('고를 수 없는 ETF로 거절되면 일반 실패 문구 대신 태그 안내를 보여주고 입력과 태그를 그대로 둔다', async () => {
    vi.spyOn(http, 'post').mockRejectedValue(
      new ApiError(400, 'INVALID_INPUT', [
        { field: 'etfTicker', code: 'ETF_NOT_SELECTABLE', reason: '고를 수 없음' },
      ]),
    )
    await render()
    await fill('제목', '본문')
    await pickTag(0)
    await submit()
    expect(wrapper.text()).toContain(
      '이 ETF는 태그로 고를 수 없어요. 다른 ETF를 고르거나 태그를 빼 주세요.',
    )
    expect(wrapper.text()).not.toContain(FAILED)
    expect(fieldValues()).toEqual({ title: '제목', content: '본문' })
    expect(wrapper.get('[data-etf-tag]').text()).toContain('테스트ETF 1호')
    expect(submitButton().attributes('disabled')).toBeUndefined()
  })

  it('태그 A로 보낸 뒤 응답 전에 태그를 바꾸면, A가 거절돼도 새 태그에 태그 안내를 붙이지 않고 일반 실패 문구를 보여준다', async () => {
    let reject!: (error: unknown) => void
    vi.spyOn(http, 'post').mockReturnValue(
      new Promise((_, r) => (reject = r)) as ReturnType<typeof http.post>,
    )
    await render()
    await fill('제목', '본문')
    await pickTag(0)
    await submit()
    await pickTag(1)
    reject(
      new ApiError(400, 'INVALID_INPUT', [
        { field: 'etfTicker', code: 'ETF_NOT_SELECTABLE', reason: '고를 수 없음' },
      ]),
    )
    await flushPromises()
    expect(wrapper.text()).not.toContain('태그로 고를 수 없어요')
    expect(wrapper.text()).toContain(FAILED)
  })

  it('태그 안내가 뜬 뒤 태그를 빼면 안내가 사라진다', async () => {
    vi.spyOn(http, 'post').mockRejectedValue(
      new ApiError(400, 'INVALID_INPUT', [
        { field: 'etfTicker', code: 'ETF_NOT_SELECTABLE', reason: '고를 수 없음' },
      ]),
    )
    await render()
    await fill('제목', '본문')
    await pickTag(0)
    await submit()
    await wrapper.get('[data-etf-tag] button').trigger('click')
    expect(wrapper.text()).not.toContain('태그로 고를 수 없어요')
  })
})

describe('PostCreatePage 등록', () => {
  it('등록 요청 중에는 버튼이 비활성이라 연속으로 눌러도 요청은 한 번이다', async () => {
    let resolve!: (value: { data: typeof created }) => void
    const post = vi
      .spyOn(http, 'post')
      .mockReturnValue(new Promise((r) => (resolve = r)) as ReturnType<typeof http.post>)
    await render()
    await fill('제목', '본문')
    await submit()
    expect(submitButton().attributes('disabled')).toBeDefined()
    await submit()
    expect(post).toHaveBeenCalledTimes(1)
    resolve({ data: created })
    await flushPromises()
  })

  it('성공하면 만든 글의 상세로 가고, 뒤로 가면 빈 글쓰기 화면이 아니라 목록이다', async () => {
    vi.spyOn(http, 'post').mockResolvedValue({ data: created })
    await render()
    await fill('제목', '본문')
    await submit()
    expect(router.currentRoute.value.path).toBe('/community/7')
    router.back()
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/community')
  })

  it.each([
    ['서버 오류', new ApiError(500, 'INTERNAL_ERROR', [])],
    ['응답 없음(시간 초과)', new NetworkError('timeout')],
    ['연결 끊김', new NetworkError('offline')],
  ])('%s면 입력을 그대로 두고 버튼을 다시 켜며 실패 문구를 보여준다', async (_, error) => {
    vi.spyOn(http, 'post').mockRejectedValue(error)
    await render()
    await fill('제목', '본문')
    await submit()
    expect(wrapper.text()).toContain(FAILED)
    expect(fieldValues()).toEqual({ title: '제목', content: '본문' })
    expect(submitButton().attributes('disabled')).toBeUndefined()
    expect(router.currentRoute.value.path).toBe('/community/new')
  })

  it('다른 탭의 로그인으로 다른 계정이 되면 이전 계정의 초안을 새 계정으로 등록하지 않는다', async () => {
    const tokenFor = (memberId: string) => `h.${btoa(JSON.stringify({ sub: memberId }))}.s`
    useAuthStore().setAccessToken(tokenFor('1'))
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: created })
    await render()
    await fill('제목', '본문')
    useAuthStore().setAccessToken(tokenFor('2'))
    await submit()
    expect(post).not.toHaveBeenCalled()
    expect(router.currentRoute.value.path).toBe('/community/new')
  })

  it('오프라인이어도 요청을 보내 실패 문구를 보여주고 다시 누를 수 있다', async () => {
    onlineManager.setOnline(false)
    try {
      const post = vi.spyOn(http, 'post').mockRejectedValue(new NetworkError('offline'))
      await render()
      await fill('제목', '본문')
      await submit()
      expect(post).toHaveBeenCalledTimes(1)
      expect(wrapper.text()).toContain(FAILED)
      expect(submitButton().attributes('disabled')).toBeUndefined()
    } finally {
      onlineManager.setOnline(true)
    }
  })

  it('이미지 첨부 입력이 없다', async () => {
    await render()
    expect(wrapper.find('input[type="file"]').exists()).toBe(false)
  })
})
