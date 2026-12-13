import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { type Component, defineComponent, h, watch } from 'vue'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter, RouterView, type Router } from 'vue-router'
import { useAccountSwitchNavigation, useAuthStore } from '@/features/auth'
import {
  clearGuestResult,
  takeMemberSubmission,
  readGuestResult,
  recordRiskProfileEvent,
  saveGuestResult,
  type GuestRiskProfileResult,
  type RiskProfileEventRequest,
  type RiskProfileResultSubmitRequest,
} from '@/features/risk-profile'
import {
  ApiError,
  createAuthCanceledError,
  http,
  MemberAuthLostError,
  NetworkError,
} from '@/shared/api'
import RiskProfileResultPage from './RiskProfileResultPage.vue'
import RiskProfileTestPage from './RiskProfileTestPage.vue'

// 지표 이벤트는 제출과 따로 본다. http.post 호출에 섞이지 않게 대신한다 (MVP-T11)
vi.mock('@/features/risk-profile/api/riskProfileEvents', () => ({
  recordRiskProfileEvent: vi.fn<(body: RiskProfileEventRequest) => Promise<void>>(() =>
    Promise.resolve(),
  ),
}))
const recorded = () => vi.mocked(recordRiskProfileEvent).mock.calls.map((c) => c[0])

// 받은 순서가 문항 ID 순서와 다르게 섞여 온다 (MVP-T02)
const ORDER = ['q04', 'q01', 'q07', 'q02', 'q05', 'q08', 'q03', 'q06', 'q09', 'q10', 'q11']

function questionList(version = 3) {
  return {
    questionVersion: version,
    items: ORDER.map((id) => ({
      questionId: id,
      text: `테스트 문항 ${id}`,
      options: [
        { optionId: `${id}-1`, text: `${id} 첫째 답` },
        { optionId: `${id}-2`, text: `${id} 둘째 답` },
      ],
    })),
  }
}

const Blank = defineComponent({ render: () => h('p', '다른 화면') })

// 로딩의 한 줄씩 보여 주기는 RiskProfileSubmitLoading.spec이 확인한다. 여기서는 결과를 받으면 바로 끝낸다
const InstantLoading = defineComponent({
  props: { result: { type: Object, default: null } },
  emits: ['done'],
  setup(props, { emit }) {
    watch(
      () => props.result,
      (result) => result && emit('done'),
      { immediate: true },
    )
    return () => h('section', { 'data-testid': 'submit-loading' }, '답을 정리하고 있어요')
  },
})

let wrapper: VueWrapper
let router: Router
let queries: QueryClient

beforeEach(() => {
  setActivePinia(createPinia())
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
})
afterEach(() => {
  vi.mocked(recordRiskProfileEvent).mockClear()
  wrapper?.unmount()
  queries.clear()
  vi.unstubAllGlobals()
  clearGuestResult()
  takeMemberSubmission(useAuthStore().generation)
  sessionStorage.clear()
  window.localStorage?.clear()
  vi.restoreAllMocks()
})

async function mountPage(
  resultPage: Component = Blank,
  startPath = '/test',
  loading: Component = InstantLoading,
  withAccountSwitchNavigation = false,
) {
  router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/test', component: RiskProfileTestPage },
      { path: '/test/result', component: resultPage },
      { path: '/:other(.*)*', component: Blank },
    ],
  })
  await router.push(startPath)
  wrapper = mount(
    defineComponent({
      setup() {
        if (withAccountSwitchNavigation) useAccountSwitchNavigation()
        return () => h(RouterView)
      },
    }),
    {
      global: {
        plugins: [router, [VueQueryPlugin, { queryClient: queries }]],
        stubs: { RiskProfileSubmitLoading: loading },
      },
    },
  )
  await flushPromises()
}

const buttonByText = (text: string) =>
  wrapper.findAll('button').find((b) => b.text().includes(text))

async function clickStart() {
  await buttonByText('시작하기')!.trigger('click')
  await flushPromises()
}

const questionText = () => wrapper.get('[data-testid="question-text"]').text()

const MY_RESULT_PATH = '/api/v1/members/me/risk-profile-result'
const SUBMIT_PATH = '/api/v1/risk-profiles/results'
const CANDIDATES_PATH = '/api/v1/etf-recommendations/test-result'
/** 문항 조회와 계정 결과 조회, 결과 페이지의 후보 조회(후보 없음)를 주소로 나눠 답한다 */
function serveGets(myResult: () => Promise<unknown>) {
  return vi.spyOn(http, 'get').mockImplementation(async (url) => {
    if (url === MY_RESULT_PATH) return { data: await myResult() }
    if (url === CANDIDATES_PATH) return { data: { items: [] } }
    return { data: questionList() }
  })
}
const myResultLink = () => wrapper.find('[data-testid="test-my-result"]')

describe('투자 스타일 테스트 시작 (MVP-T01)', () => {
  it('비회원이 로그인 없이 /test에서 시작 화면을 보고 [시작하기]로 첫 문항에 간다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    await mountPage()
    expect(wrapper.find('[data-testid="test-start"]').exists()).toBe(true)

    await clickStart()

    expect(questionText()).toBe('테스트 문항 q04')
  })

  it("시작 화면에 '약 2분'·'11문항'과 안내 한 줄이 있다", async () => {
    await mountPage()
    const start = wrapper.get('[data-testid="test-start"]').text()
    expect(start).toContain('약 2분')
    expect(start).toContain('11문항')
    expect(start).toContain('정답은 없어요. 지금 내 마음 가는 대로 골라주세요.')
  })

  it('계정에 결과가 있는 회원에게 [내 결과 보기]가 나오고, 누르면 /test/result?view=account로 간다 (MVP-T06)', async () => {
    useAuthStore().setAccessToken('test-access')
    serveGets(async () => ({ ...MEMBER_RESULT, questionVersionChanged: false }))
    await mountPage()

    await myResultLink().trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test/result?view=account')
  })

  it('계정에 결과가 없는 회원(RISK_PROFILE_RESULT_NOT_FOUND)에게는 [내 결과 보기]가 없고 오류 안내도 없다', async () => {
    useAuthStore().setAccessToken('test-access')
    serveGets(async () => {
      throw new ApiError(404, 'RISK_PROFILE_RESULT_NOT_FOUND', [])
    })
    await mountPage()

    expect(myResultLink().exists()).toBe(false)
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('비회원에게는 [내 결과 보기]가 없고 계정 결과를 조회하지 않는다', async () => {
    const get = serveGets(async () => MEMBER_RESULT)
    await mountPage()

    expect(myResultLink().exists()).toBe(false)
    expect(get).not.toHaveBeenCalledWith(MY_RESULT_PATH, expect.anything())
  })

  it('문항 조회에 실패하면 시작 화면에 안내를 보이고 다시 시작할 수 있다', async () => {
    const get = vi
      .spyOn(http, 'get')
      .mockRejectedValueOnce(new Error('조회 실패'))
      .mockResolvedValue({ data: questionList() })
    await mountPage()

    await clickStart()
    expect(wrapper.get('[data-testid="test-start"]').text()).toContain('문항을 불러오지 못했어요')

    await clickStart()
    expect(questionText()).toBe('테스트 문항 q04')
    expect(get).toHaveBeenCalledTimes(2)
  })

  it('테스트 중 다른 화면으로 갔다가 /test로 돌아오면 시작 화면이다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    await mountPage()
    await clickStart()

    await router.push('/')
    await router.push('/test')
    await flushPromises()

    expect(wrapper.find('[data-testid="test-start"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="question-text"]').exists()).toBe(false)
  })

  it('시작 화면과 문항 화면 문구에 적합성·등급 표현이 없다 (ADR 0019)', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    await mountPage()
    const texts = [wrapper.text()]
    await clickStart()
    texts.push(wrapper.text())

    for (const text of texts) {
      expect(text).not.toMatch(/적합|등급/)
    }
  })
})

const progress = () => wrapper.get('[data-testid="question-progress"]').text().replace(/\s/g, '')
const optionText = (optionId: string) =>
  `${optionId.slice(0, 3)} ${optionId.endsWith('-1') ? '첫째' : '둘째'} 답`
const option = (optionId: string) =>
  wrapper.findAll('button').find((b) => b.text().includes(optionText(optionId)))!

async function choose(optionId: string) {
  await option(optionId).trigger('click')
  await flushPromises()
}

/** 첫째 답으로 n문항을 답한다 */
async function answerFirst(n: number) {
  for (let i = 0; i < n; i++) await choose(`${ORDER[i]}-1`)
}

describe('문항과 답 (MVP-T02·T03)', () => {
  it('문항은 API가 준 순서로 나오고, 마지막 문항까지 가는 동안 문항 조회는 한 번이다', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    await mountPage()
    await clickStart()

    const seen = [questionText()]
    for (let i = 0; i < ORDER.length - 1; i++) {
      await choose(`${ORDER[i]}-1`)
      seen.push(questionText())
    }

    expect(seen).toEqual(ORDER.map((id) => `테스트 문항 ${id}`))
    expect(get).toHaveBeenCalledTimes(1)
  })

  it('진행률이 현재 문항 번호/11로 바뀐다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    await mountPage()
    await clickStart()
    expect(progress()).toBe('01/11')

    await choose('q04-1')
    expect(progress()).toBe('02/11')

    await buttonByText('이전 질문으로')!.trigger('click')
    expect(progress()).toBe('01/11')
  })

  it('[이전]으로 돌아가면 고른 답이 보이고, 다른 답을 고르면 그 답으로 바뀐다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    await mountPage()
    await clickStart()
    await choose('q04-1')

    await buttonByText('이전 질문으로')!.trigger('click')
    expect(option('q04-1').attributes('aria-pressed')).toBe('true')

    await choose('q04-2')
    await buttonByText('이전 질문으로')!.trigger('click')
    expect(option('q04-2').attributes('aria-pressed')).toBe('true')
    expect(option('q04-1').attributes('aria-pressed')).toBe('false')
  })

  it('첫 문항에서는 [이전]이 꺼져 있다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    await mountPage()
    await clickStart()
    expect(buttonByText('이전 질문으로')!.attributes('disabled')).toBeDefined()
  })

  it('마지막 문항 전에는 [결과 보기]가 없고, 마지막 문항은 답을 고르기 전까지 [결과 보기]가 꺼져 있다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    await mountPage()
    await clickStart()
    await answerFirst(9)
    expect(buttonByText('결과 보기')).toBeUndefined()

    await choose('q10-1')
    expect(questionText()).toBe('테스트 문항 q11')
    expect(buttonByText('결과 보기')!.attributes('disabled')).toBeDefined()

    await choose('q11-1')
    expect(questionText()).toBe('테스트 문항 q11')
    expect(buttonByText('결과 보기')!.attributes('disabled')).toBeUndefined()
  })
})

const RESULT = {
  profileType: 'S-M-I',
  investmentPeriod: '1년 안',
  interestTopic: '상관없음',
  riskLimit: 4,
  questionVersion: 3,
  axes: [
    { axis: 'SWING', side: 'S', reason: null },
    { axis: 'BASKET', side: 'M', reason: null },
    { axis: 'PAYOUT', side: 'I', reason: null },
  ],
}
const GUEST_RESULT = { ...RESULT, resultId: '00000000-0000-4000-8000-0000000000aa' }
const MEMBER_RESULT = { ...RESULT, resultId: null }

type SubmitBody = RiskProfileResultSubmitRequest
const bodies = (post: { mock: { calls: unknown[][] } }) =>
  post.mock.calls.map((c) => c[1] as SubmitBody)

async function submit() {
  await buttonByText('결과 보기')!.trigger('click')
  await flushPromises()
}

/** 시작해서 11문항을 첫째 답으로 고르고 제출한다 */
async function runTest() {
  await clickStart()
  await answerFirst(ORDER.length)
  await submit()
}

describe('제출 (MVP-T04 보충)', () => {
  it('제출 본문에 시도 ID·문항 버전·11개 답·진입 경로 home이 있다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList(3) })
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: GUEST_RESULT })
    await mountPage()
    await runTest()

    const [body] = bodies(post)
    expect(post.mock.calls[0]![0]).toBe('/api/v1/risk-profiles/results')
    expect(body).toEqual({
      attemptId: expect.stringMatching(
        /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/,
      ),
      questionVersion: 3,
      answers: ORDER.map((id) => ({ questionId: id, optionId: `${id}-1` })),
      entryPath: 'home',
    })
  })

  it('공유 화면에서 온 시작(?entry=share&ref=copy)은 진입 경로 share와 유입 채널 copy를 담는다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList(3) })
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: GUEST_RESULT })
    await mountPage(Blank, '/test?entry=share&ref=copy')
    await runTest()

    expect(bodies(post)[0]).toMatchObject({ entryPath: 'share', channel: 'copy' })
  })

  it('공유 화면에서 왔는데 ref가 모르는 값이면 진입 경로 share에 유입 채널은 없다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList(3) })
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: GUEST_RESULT })
    await mountPage(Blank, '/test?entry=share&ref=kakao')
    await runTest()

    expect(bodies(post)[0]!.entryPath).toBe('share')
    expect(bodies(post)[0]).not.toHaveProperty('channel')
  })

  it('11문항에 모두 답하기 전에는 제출되지 않는다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: GUEST_RESULT })
    await mountPage()
    await clickStart()
    await answerFirst(ORDER.length - 1)

    await buttonByText('결과 보기')!.trigger('click')
    await flushPromises()

    expect(post).not.toHaveBeenCalled()
  })

  it('[이전]으로 돌아가 답을 바꾸면 바꾼 답이 제출된다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: GUEST_RESULT })
    await mountPage()
    await clickStart()
    await answerFirst(2)
    await buttonByText('이전 질문으로')!.trigger('click')
    await buttonByText('이전 질문으로')!.trigger('click')
    await choose('q04-2')
    for (const id of ORDER.slice(1)) await choose(`${id}-1`)
    await submit()

    expect(bodies(post)[0]!.answers[0]).toEqual({ questionId: 'q04', optionId: 'q04-2' })
  })

  it('[시작하기]를 누를 때마다 다른 시도 ID로 제출된다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: GUEST_RESULT })
    await mountPage()
    await runTest()
    await router.push('/test')
    await flushPromises()
    await runTest()

    const [first, second] = bodies(post)
    expect(first!.attemptId).not.toBe(second!.attemptId)
  })

  it('비회원이 제출에 성공하면 /test/result로 가고, 같은 탭에 결과와 resultId가 남는다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    vi.spyOn(http, 'post').mockResolvedValue({ data: GUEST_RESULT })
    await mountPage()
    await runTest()

    expect(router.currentRoute.value.fullPath).toBe('/test/result')
    expect(readGuestResult()).toEqual(GUEST_RESULT)
  })

  it('회원 제출은 완료 화면으로 가고 탭의 비회원 결과는 유지한다', async () => {
    useAuthStore().setAccessToken('test-access')
    saveGuestResult(GUEST_RESULT as GuestRiskProfileResult)
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    vi.spyOn(http, 'post').mockResolvedValue({ data: MEMBER_RESULT })
    await mountPage()
    await runTest()

    expect(router.currentRoute.value.fullPath).toBe('/test/result?view=account&submitted=1')
    expect(readGuestResult()).toEqual(GUEST_RESULT)
  })
})

describe('결과 페이지로 이어서 (MVP-T05)', () => {
  it('같은 시도의 재전송 결과를 완료 화면에 표시하고, 다시 보기에서는 최신 결과를 읽는다', async () => {
    useAuthStore().setAccessToken('test-access')
    let saved = { ...MEMBER_RESULT, questionVersionChanged: false }
    serveGets(async () => saved)
    const post = vi
      .spyOn(http, 'post')
      .mockRejectedValueOnce(new NetworkError('timeout'))
      .mockResolvedValueOnce({ data: MEMBER_RESULT })
    await mountPage(RiskProfileResultPage)
    await runTest()

    // 시도 A 응답이 유실된 사이 다른 탭에서 시도 B를 저장했다.
    saved = { ...saved, profileType: 'D-T-G' }
    await buttonByText('다시 보내기')!.trigger('click')
    await flushPromises()

    const [first, second] = bodies(post)
    expect(second).toEqual(first)
    expect(router.currentRoute.value.fullPath).toBe('/test/result?view=account&submitted=1')
    expect(wrapper.get('[data-testid="result-type-name"]').text()).toBe('차곡차곡 수집가')
    expect(readGuestResult()).toBeNull()

    await router.push('/test')
    await flushPromises()
    await wrapper.get('a[href="/test/result?view=account"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/test/result?view=account')
    expect(wrapper.get('[data-testid="result-type-name"]').text()).toBe('느긋한 탐험가')

    // 메모리에 제출 응답이 없는 상태로 완료 URL을 다시 열어도 최신 결과를 읽는다.
    await router.push('/test')
    await router.push('/test/result?view=account&submitted=1')
    await flushPromises()
    expect(wrapper.get('[data-testid="result-type-name"]').text()).toBe('느긋한 탐험가')
  })

  it('결과 페이지에서 [다시 하기]를 누르면 시작 화면으로 가고, 다음 제출은 새 시도 ID다', async () => {
    serveGets(() => Promise.reject(new Error('계정 결과를 부르지 않는다')))
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: GUEST_RESULT })
    await mountPage(RiskProfileResultPage)
    await runTest()

    await wrapper.get('[data-testid="result-restart"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="test-start"]').exists()).toBe(true)
    await runTest()

    const [first, second] = bodies(post)
    expect(second!.attemptId).not.toBe(first!.attemptId)
  })
})

describe('제출 로딩', () => {
  it('제출하는 동안 로딩 화면이 나오고, 결과를 받아 로딩이 끝나면 결과 화면으로 간다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    let respond!: (value: unknown) => void
    vi.spyOn(http, 'post').mockReturnValue(new Promise((resolve) => (respond = resolve)))
    await mountPage()
    await runTest()
    expect(wrapper.find('[data-testid="submit-loading"]').exists()).toBe(true)
    expect(router.currentRoute.value.path).toBe('/test')

    respond({ data: GUEST_RESULT })
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test/result')
  })
})

describe('제출 실패 (MVP-T04 보충)', () => {
  it.each([
    ['시간 초과', new NetworkError('timeout')],
    ['네트워크 끊김', new NetworkError('offline')],
    ['서버 오류', new ApiError(500, 'INTERNAL_ERROR', [])],
    ['로그인이 끝남', new ApiError(401, 'AUTH_TOKEN_INVALID', [])],
    ['다른 탭에서 로그인 상태가 바뀜', createAuthCanceledError()],
  ])(
    '응답을 받지 못하면(%s) [다시 보내기]가 같은 시도 ID·같은 답으로 다시 보낸다',
    async (_, error) => {
      vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
      const post = vi
        .spyOn(http, 'post')
        .mockRejectedValueOnce(error)
        .mockResolvedValue({ data: GUEST_RESULT })
      await mountPage()
      await runTest()
      expect(router.currentRoute.value.path).toBe('/test')

      await buttonByText('다시 보내기')!.trigger('click')
      await flushPromises()

      const [first, second] = bodies(post)
      expect(second).toEqual(first)
      expect(router.currentRoute.value.fullPath).toBe('/test/result')
    },
  )

  it('문항 버전이 바뀌었다는 409를 받으면 안내와 [다시 하기]가 나오고, [다시 하기]는 새 시도로 시작 화면부터 다시 한다', async () => {
    const get = vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    const post = vi
      .spyOn(http, 'post')
      .mockRejectedValueOnce(new ApiError(409, 'RISK_PROFILE_QUESTION_VERSION_CHANGED', []))
      .mockResolvedValue({ data: GUEST_RESULT })
    await mountPage()
    await runTest()
    expect(wrapper.text()).toContain('문항이 바뀌었어요. 처음부터 다시 해 주세요')
    expect(buttonByText('다시 보내기')).toBeUndefined()

    await buttonByText('다시 하기')!.trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="test-start"]').exists()).toBe(true)

    await runTest()
    const [first, second] = bodies(post)
    expect(second!.attemptId).not.toBe(first!.attemptId)
    expect(get).toHaveBeenCalledTimes(2)
  })

  it.each([
    ['복구 기간이 지난 410', new ApiError(410, 'RISK_PROFILE_ATTEMPT_EXPIRED', [])],
    ['같은 시도에 다른 답인 409', new ApiError(409, 'RISK_PROFILE_ATTEMPT_CONFLICT', [])],
    ['검증에 걸린 400', new ApiError(400, 'INVALID_INPUT', [])],
  ])('%s 응답이면 다시 테스트하도록 안내하고 [다시 하기]만 보여 준다', async (_, error) => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    vi.spyOn(http, 'post').mockRejectedValue(error)
    await mountPage()
    await runTest()

    expect(wrapper.text()).toContain('처음부터 다시')
    expect(buttonByText('다시 하기')).toBeDefined()
    expect(buttonByText('다시 보내기')).toBeUndefined()
    expect(wrapper.text()).not.toMatch(/적합|등급/)
  })
})

describe('제출 예외', () => {
  it('[결과 보기]를 빠르게 두 번 눌러도 한 번만 보낸다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: GUEST_RESULT })
    await mountPage()
    await clickStart()
    await answerFirst(ORDER.length)

    const button = buttonByText('결과 보기')!
    await Promise.all([button.trigger('click'), button.trigger('click')])
    await flushPromises()

    expect(post).toHaveBeenCalledTimes(1)
  })

  it('탭에 결과를 남기지 못해도 결과 화면으로 가고, 이 화면에서는 방금 결과를 읽을 수 있다', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    // jsdom의 sessionStorage는 속성 대입을 저장 값으로 받아 spyOn이 먹지 않는다. 통째로 바꾼다
    const setItem = vi.fn<(key: string, value: string) => void>(() => {
      throw new DOMException('가득 참', 'QuotaExceededError')
    })
    vi.stubGlobal('sessionStorage', {
      getItem: () => null,
      setItem,
      removeItem: vi.fn<(key: string) => void>(),
      clear: vi.fn<() => void>(),
    })
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    vi.spyOn(http, 'post').mockResolvedValue({ data: GUEST_RESULT })
    await mountPage()
    await runTest()

    expect(setItem).toHaveBeenCalled()
    expect(readGuestResult()?.resultId).toBe(GUEST_RESULT.resultId)
    expect(router.currentRoute.value.fullPath).toBe('/test/result')
  })

  it('문항이 하나도 오지 않으면 시작 화면에 안내한다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: { questionVersion: 3, items: [] } })
    await mountPage()
    await clickStart()

    expect(wrapper.get('[data-testid="test-start"]').text()).toContain('문항을 불러오지 못했어요')
  })
})

describe('제출과 화면 이탈·로그인 복원', () => {
  it('제출을 기다리는 중 화면을 떠나면 늦게 온 결과가 탭의 새 결과를 덮어쓰지 않는다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    let respond!: (value: unknown) => void
    vi.spyOn(http, 'post').mockReturnValue(new Promise((resolve) => (respond = resolve)))
    await mountPage()
    await runTest()

    await router.push('/other')
    await flushPromises()
    const newer: GuestRiskProfileResult = {
      ...(GUEST_RESULT as GuestRiskProfileResult),
      resultId: '00000000-0000-4000-8000-00000000000b',
    }
    saveGuestResult(newer)
    respond({ data: GUEST_RESULT })
    await flushPromises()

    expect(readGuestResult()?.resultId).toBe(newer.resultId)
    expect(router.currentRoute.value.path).toBe('/other')
  })

  it('로그인 복원이 끝난 뒤에 제출한다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: MEMBER_RESULT })
    let restored!: () => void
    vi.spyOn(useAuthStore(), 'whenRestored').mockReturnValue(
      new Promise<void>((resolve) => (restored = resolve)),
    )
    await mountPage()
    await runTest()
    expect(post).not.toHaveBeenCalled()

    restored()
    await flushPromises()
    expect(post).toHaveBeenCalledTimes(1)
  })
})

describe('지표 이벤트 (MVP-T11)', () => {
  it('[시작하기]를 누를 때마다 새 시도 ID와 진입 경로 home으로 테스트 시작을 남긴다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: GUEST_RESULT })
    await mountPage()
    await runTest()
    await router.push('/test')
    await flushPromises()
    await clickStart()

    const starts = recorded().filter((e) => e.eventType === 'test_start')
    expect(starts).toEqual([
      { eventType: 'test_start', attemptId: bodies(post)[0]!.attemptId, entryPath: 'home' },
      { eventType: 'test_start', attemptId: expect.any(String), entryPath: 'home' },
    ])
    expect(starts[1]!.attemptId).not.toBe(starts[0]!.attemptId)
  })

  it('테스트 시작 기록이 끝나지 않아도 문항 화면으로 넘어간다', async () => {
    vi.mocked(recordRiskProfileEvent).mockReturnValueOnce(new Promise(() => {}))
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    await mountPage()

    await clickStart()

    expect(questionText()).toBe('테스트 문항 q04')
  })

  it('제출 뒤 결과 화면으로 이동하면 그 시도의 결과 도달을 한 번 남긴다', async () => {
    serveGets(() => Promise.reject(new Error('계정 결과를 부르지 않는다')))
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: GUEST_RESULT })
    await mountPage(RiskProfileResultPage)
    await runTest()

    expect(router.currentRoute.value.fullPath).toBe('/test/result')
    expect(recorded().filter((e) => e.eventType === 'result_reached')).toEqual([
      { eventType: 'result_reached', attemptId: bodies(post)[0]!.attemptId },
    ])
  })

  it('같은 계정의 로그인 세대가 바뀌면 계정 결과가 표시된 뒤에만 결과 도달을 남긴다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    const saved = { ...MEMBER_RESULT, questionVersionChanged: false }
    let respond!: (result: typeof saved) => void
    const waiting = new Promise<typeof saved>((resolve) => (respond = resolve))
    serveGets(() =>
      router.currentRoute.value.path === '/test/result' ? waiting : Promise.resolve(saved),
    )
    const post = vi.spyOn(http, 'post').mockResolvedValue({ data: MEMBER_RESULT })
    const loading = defineComponent({
      props: { result: Object },
      emits: ['done'],
      template: '<button v-if="result" @click="$emit(\'done\')">결과로 이동</button>',
    })
    await mountPage(RiskProfileResultPage, '/test', loading)
    await runTest()

    auth.setAccessToken('test-access')
    await buttonByText('결과로 이동')!.trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test/result?view=account')
    expect(wrapper.find('[data-testid="result-loading"]').exists()).toBe(true)
    const reached = () => recorded().filter((event) => event.eventType === 'result_reached')
    expect(reached()).toEqual([])

    respond(saved)
    await flushPromises()
    expect(wrapper.get('[data-testid="result-type-name"]').text()).toBe('차곡차곡 수집가')
    expect(reached()).toEqual([
      { eventType: 'result_reached', attemptId: bodies(post)[0]!.attemptId },
    ])

    await router.push('/')
    await router.push('/test/result?view=account')
    await flushPromises()
    expect(reached()).toHaveLength(1)
  })

  it('회원 결과로 가는 사이 로그아웃되어 결과 없이 시작 화면으로 돌아가면 결과 도달을 남기지 않는다', async () => {
    useAuthStore().setAccessToken('test-access')
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    vi.spyOn(http, 'post').mockResolvedValue({ data: MEMBER_RESULT })
    await mountPage(RiskProfileResultPage)
    router.beforeEach((to) => {
      if (to.path === '/test/result') useAuthStore().logout()
    })
    await runTest()

    expect(router.currentRoute.value.path).toBe('/test')
    expect(recorded().filter((e) => e.eventType === 'result_reached')).toEqual([])
  })

  it('결과 화면으로 이동하지 못하면 결과 도달을 남기지 않는다', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    vi.spyOn(http, 'post').mockResolvedValue({ data: GUEST_RESULT })
    await mountPage()
    router.beforeEach((to) => to.path !== '/test/result')
    await runTest()

    expect(router.currentRoute.value.fullPath).toBe('/test')
    expect(recorded().filter((e) => e.eventType === 'result_reached')).toEqual([])
  })

  it('결과 페이지를 바로 열거나 다시 열면(새로고침·다시 보기) 결과 도달을 남기지 않는다', async () => {
    saveGuestResult(GUEST_RESULT as GuestRiskProfileResult)
    await mountPage(RiskProfileResultPage)

    await router.push('/test/result')
    await flushPromises()
    await router.push('/')
    await router.push('/test/result')
    await flushPromises()

    expect(wrapper.get('[data-testid="result-type-name"]').text()).toBe('차곡차곡 수집가')
    expect(recorded()).toEqual([])
  })

  it('공유 화면에서 온 시작은 진입 경로 share와 링크의 ref를 유입 채널로 남긴다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    await mountPage(Blank, '/test?entry=share&ref=copy')

    await clickStart()

    expect(recorded().filter((e) => e.eventType === 'test_start')).toEqual([
      {
        eventType: 'test_start',
        attemptId: expect.any(String),
        entryPath: 'share',
        channel: 'copy',
      },
    ])
  })

  it('공유 화면에서 왔지만 ref가 없거나 모르는 값이면 유입 채널 없이 진입 경로 share로 남긴다', async () => {
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList() })
    await mountPage(Blank, '/test?entry=share&ref=kakao')

    await clickStart()

    expect(recorded().filter((e) => e.eventType === 'test_start')).toEqual([
      { eventType: 'test_start', attemptId: expect.any(String), entryPath: 'share' },
    ])
  })
})

describe('시작 화면에서 로그인이 지워진 뒤 (#153)', () => {
  /** 계정 결과 조회 중 재발급까지 실패해 이 탭의 로그인이 지워진 회원 */
  async function mountWithLostLogin(startPath = '/test') {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    serveGets(async () => {
      throw new ApiError(401, 'AUTH_REFRESH_INVALID', [])
    })
    await mountPage(Blank, startPath)
    auth.clearAfterAuthFailure()
    await flushPromises()
    return auth
  }
  /** 제출 때 로그인 상태를 남기고, 회원이면 회원 결과를 돌려준다 */
  function servePostByLogin() {
    const loggedInAtSubmit: boolean[] = []
    const post = vi.spyOn(http, 'post').mockImplementation(async () => {
      const loggedIn = useAuthStore().isLoggedIn
      loggedInAtSubmit.push(loggedIn)
      return { data: loggedIn ? MEMBER_RESULT : GUEST_RESULT }
    })
    return { post, loggedInAtSubmit }
  }
  const loginChoice = () => wrapper.find('[data-testid="test-login-choice"]')

  it('[시작하기]를 누르면 문항보다 먼저 로그인 복원을 시도한다', async () => {
    const auth = await mountWithLostLogin()
    const refresh = vi.spyOn(auth, 'refresh').mockImplementation(() => new Promise(() => {}))

    await clickStart()

    expect(refresh).toHaveBeenCalledTimes(1)
    expect(wrapper.find('[data-testid="question-text"]').exists()).toBe(false)
  })

  it('복원 중 홈으로 떠나면 성공한 뒤에도 시작 이벤트를 보내지 않는다', async () => {
    const auth = await mountWithLostLogin('/test?entry=share&ref=copy')
    let finishRefresh!: (token: string) => void
    vi.spyOn(auth, 'refresh').mockImplementation(
      () => new Promise<string>((resolve) => (finishRefresh = resolve)),
    )
    await clickStart()
    await router.push('/')
    auth.setAccessToken('restored-access')
    finishRefresh('restored-access')
    await flushPromises()

    expect(router.currentRoute.value.path).toBe('/')
    expect(recorded()).toEqual([])
  })

  it('복원에 성공하면 회원으로 제출되고 계정 결과 화면으로 간다', async () => {
    const auth = await mountWithLostLogin()
    vi.spyOn(auth, 'refresh').mockImplementation(async () => {
      auth.setAccessToken('restored-access')
      return 'restored-access'
    })
    const { loggedInAtSubmit } = servePostByLogin()

    await runTest()

    expect(loggedInAtSubmit).toEqual([true])
    expect(router.currentRoute.value.fullPath).toBe('/test/result?view=account&submitted=1')
  })

  it('이 화면에서 로그아웃한 사용자는 복원을 시도하지 않고 비회원으로 시작한다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    serveGets(async () => {
      throw new ApiError(404, 'RISK_PROFILE_RESULT_NOT_FOUND', [])
    })
    await mountPage()
    auth.logout()
    await flushPromises()
    const refresh = vi.spyOn(auth, 'refresh')

    await clickStart()

    expect(refresh).not.toHaveBeenCalled()
    expect(questionText()).toBe('테스트 문항 q04')
  })

  it("복원에 실패하면 '로그인 후 진행'과 '비회원으로 계속'이 나오고, 고르기 전에는 시작하지 않는다", async () => {
    const auth = await mountWithLostLogin()
    vi.spyOn(auth, 'refresh').mockRejectedValue(new ApiError(401, 'AUTH_REFRESH_INVALID', []))
    const { post } = servePostByLogin()

    await clickStart()

    expect(loginChoice().text()).toContain('로그인 후 진행')
    expect(loginChoice().text()).toContain('비회원으로 계속')
    expect(buttonByText('시작하기')).toBeUndefined()
    expect(wrapper.find('[data-testid="question-text"]').exists()).toBe(false)
    expect(recorded()).toEqual([])
    expect(post).not.toHaveBeenCalled()
  })

  it('복원하는 사이 다른 로그인으로 복원이 취소되면 선택 안내 없이 회원으로 다시 시작할 수 있다', async () => {
    const auth = await mountWithLostLogin()
    vi.spyOn(auth, 'refresh').mockImplementation(async () => {
      auth.setAccessToken('other-tab-access')
      throw createAuthCanceledError()
    })

    await clickStart()

    expect(loginChoice().exists()).toBe(false)
    expect(buttonByText('시작하기')!.attributes('disabled')).toBeUndefined()
  })

  it('예상하지 못한 복원 오류는 남기고, 선택 안내를 보인다', async () => {
    const auth = await mountWithLostLogin()
    const unexpected = new TypeError('테스트 오류')
    vi.spyOn(auth, 'refresh').mockRejectedValue(unexpected)
    const logged = vi.spyOn(console, 'error').mockImplementation(() => {})

    await clickStart()

    expect(logged).toHaveBeenCalledWith(unexpected)
    expect(loginChoice().exists()).toBe(true)
  })

  it('[로그인 후 진행]은 로그인 뒤 이 시작 화면(공유 진입 쿼리 포함)으로 돌아오게 로그인 화면으로 간다', async () => {
    const auth = await mountWithLostLogin('/test?entry=share&ref=copy')
    vi.spyOn(auth, 'refresh').mockRejectedValue(new ApiError(401, 'AUTH_REFRESH_INVALID', []))
    await clickStart()

    await buttonByText('로그인 후 진행')!.trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.returnTo).toBe('/test?entry=share&ref=copy')
  })

  it('[비회원으로 계속]을 고르면 비회원으로 시작해 탭 결과로 간다', async () => {
    const auth = await mountWithLostLogin()
    vi.spyOn(auth, 'refresh').mockRejectedValue(new ApiError(401, 'AUTH_REFRESH_INVALID', []))
    const { loggedInAtSubmit } = servePostByLogin()
    await clickStart()

    await buttonByText('비회원으로 계속')!.trigger('click')
    await flushPromises()
    expect(questionText()).toBe('테스트 문항 q04')
    await answerFirst(ORDER.length)
    await submit()

    expect(loggedInAtSubmit).toEqual([false])
    expect(router.currentRoute.value.fullPath).toBe('/test/result')
    expect(readGuestResult()).toEqual(GUEST_RESULT)
  })

  it('[비회원으로 계속]을 고른 시도는 제출 전에 같은 계정이 복원돼도 토큰 없이 비회원으로 저장한다', async () => {
    const auth = await mountWithLostLogin()
    vi.spyOn(auth, 'refresh').mockRejectedValue(new ApiError(401, 'AUTH_REFRESH_INVALID', []))
    // 토큰을 싣지 않는 요청(authIndependent)만 비회원으로 저장된다. 그 밖에는 로그인 상태를 따른다
    const post = vi.spyOn(http, 'post').mockImplementation(async (_url, _body, config) => ({
      data: config?.authIndependent || !useAuthStore().isLoggedIn ? GUEST_RESULT : MEMBER_RESULT,
    }))
    await clickStart()
    await buttonByText('비회원으로 계속')!.trigger('click')
    await flushPromises()
    await answerFirst(ORDER.length)

    // 다른 탭에서 같은 계정으로 다시 로그인해 이 탭에 토큰이 복원된다
    auth.setAccessToken('restored-access')
    await flushPromises()
    expect(questionText()).toBe('테스트 문항 q11')
    await submit()

    expect(post).toHaveBeenCalledTimes(1)
    expect(post.mock.calls[0]![2]).toMatchObject({ authIndependent: true, skipAuthRefresh: true })
    expect(router.currentRoute.value.fullPath).toBe('/test/result')
    expect(readGuestResult()).toEqual(GUEST_RESULT)
  })

  it('비회원 선택 후 문항 버전 변경으로 다시 시작해도 탭에만 저장한다', async () => {
    const auth = await mountWithLostLogin()
    vi.spyOn(auth, 'refresh').mockRejectedValue(new ApiError(401, 'AUTH_REFRESH_INVALID', []))
    const post = vi
      .spyOn(http, 'post')
      .mockRejectedValueOnce(new ApiError(409, 'RISK_PROFILE_QUESTION_VERSION_CHANGED', []))
      .mockResolvedValue({ data: GUEST_RESULT })

    await clickStart()
    await buttonByText('비회원으로 계속')!.trigger('click')
    await flushPromises()
    await answerFirst(ORDER.length)
    await submit()
    await buttonByText('다시 하기')!.trigger('click')
    await flushPromises()
    await clickStart()

    auth.setAccessToken('restored-access')
    await flushPromises()
    await answerFirst(ORDER.length)
    await submit()

    expect(post).toHaveBeenCalledTimes(2)
    const [first, second] = bodies(post)
    expect(second!.attemptId).not.toBe(first!.attemptId)
    expect(post.mock.calls[1]![2]).toMatchObject({ authIndependent: true, skipAuthRefresh: true })
    expect(router.currentRoute.value.fullPath).toBe('/test/result')
    expect(readGuestResult()).toEqual(GUEST_RESULT)
  })

  it('[비회원으로 계속]을 고른 시도는 다시 보내기도 비회원으로 저장한다', async () => {
    const auth = await mountWithLostLogin()
    vi.spyOn(auth, 'refresh').mockRejectedValue(new ApiError(401, 'AUTH_REFRESH_INVALID', []))
    const post = vi
      .spyOn(http, 'post')
      .mockRejectedValueOnce(new NetworkError('timeout'))
      .mockImplementation(async () => ({ data: GUEST_RESULT }))
    await clickStart()
    await buttonByText('비회원으로 계속')!.trigger('click')
    await flushPromises()
    await answerFirst(ORDER.length)
    await submit()

    auth.setAccessToken('restored-access')
    await flushPromises()
    await buttonByText('다시 보내기')!.trigger('click')
    await flushPromises()

    expect(post).toHaveBeenCalledTimes(2)
    for (const call of post.mock.calls) {
      expect(call[2]).toMatchObject({ authIndependent: true, skipAuthRefresh: true })
    }
    expect(router.currentRoute.value.fullPath).toBe('/test/result')
  })
})

describe('문항 도중 로그인이 지워진 뒤 (#190)', () => {
  const PAUSED_KEY = 'riskProfile.pausedAttempt'
  const REFRESH_FAILED = new ApiError(401, 'AUTH_REFRESH_INVALID', [])
  const loginChoice = () => wrapper.find('[data-testid="test-login-choice"]')
  const selected = () =>
    wrapper.findAll('button[aria-pressed="true"]').map((b) => b.text().replace(/\s+/g, ' '))

  /** 회원으로 시작해 10문항을 답한 뒤 자동 인증 실패로 로그인이 지워진다 */
  async function loseLoginMidTest(startPath = '/test') {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    serveGets(async () => {
      throw new ApiError(404, 'RISK_PROFILE_RESULT_NOT_FOUND', [])
    })
    await mountPage(Blank, startPath)
    await clickStart()
    await answerFirst(ORDER.length - 1)
    auth.clearAfterAuthFailure()
    await flushPromises()
    await choose(`${ORDER.at(-1)}-1`)
    return auth
  }
  /** 제출 때 로그인 상태를 남기고, 회원이면 회원 결과를 돌려준다 */
  function servePostByLogin() {
    const loggedInAtSubmit: boolean[] = []
    // 결과 제출만 센다. 로그인 복원 같은 다른 요청은 섞지 않는다
    const post = vi.spyOn(http, 'post').mockImplementation(async (url, _body, config) => {
      if (url !== SUBMIT_PATH) throw new ApiError(401, 'AUTH_REFRESH_INVALID', [])
      const loggedIn = !config?.authIndependent && useAuthStore().isLoggedIn
      loggedInAtSubmit.push(loggedIn)
      return { data: loggedIn ? MEMBER_RESULT : GUEST_RESULT }
    })
    return { post, loggedInAtSubmit }
  }
  function restoreSucceeds(auth: ReturnType<typeof useAuthStore>) {
    return vi.spyOn(auth, 'refresh').mockImplementation(async () => {
      auth.setAccessToken('restored-access')
      return 'restored-access'
    })
  }
  /** 다른 화면에 다녀온 것처럼 테스트 화면을 새로 띄운다 */
  async function remount(path = '/test') {
    wrapper.unmount()
    queries.clear()
    await mountPage(Blank, path)
  }
  const startedAttemptId = () => recorded()[0]!.attemptId

  it('[결과 보기]를 누르면 제출보다 먼저 로그인 복원을 시도한다', async () => {
    const auth = await loseLoginMidTest()
    const refresh = vi.spyOn(auth, 'refresh').mockImplementation(() => new Promise(() => {}))
    const { post } = servePostByLogin()

    await submit()

    expect(refresh).toHaveBeenCalledTimes(1)
    expect(post).not.toHaveBeenCalled()
  })

  it('복원에 성공하면 회원으로 제출되고 계정 결과 화면으로 간다', async () => {
    const auth = await loseLoginMidTest()
    restoreSucceeds(auth)
    const { loggedInAtSubmit } = servePostByLogin()

    await submit()

    expect(loggedInAtSubmit).toEqual([true])
    expect(router.currentRoute.value.fullPath).toBe('/test/result?view=account&submitted=1')
  })

  it('제출이 401을 받고 로그인이 지워진 뒤 [다시 보내기]도 복원을 먼저 하고 같은 시도로 회원 제출한다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    serveGets(async () => {
      throw new ApiError(404, 'RISK_PROFILE_RESULT_NOT_FOUND', [])
    })
    await mountPage()
    const post = vi
      .spyOn(http, 'post')
      .mockImplementationOnce(async () => {
        // Access가 끝났고 재발급도 실패해 이 탭의 로그인이 지워진다
        auth.clearAfterAuthFailure()
        throw new ApiError(401, 'AUTH_TOKEN_INVALID', [])
      })
      .mockImplementation(async () => ({
        data: useAuthStore().isLoggedIn ? MEMBER_RESULT : GUEST_RESULT,
      }))
    await runTest()
    const refresh = restoreSucceeds(auth)

    await buttonByText('다시 보내기')!.trigger('click')
    await flushPromises()

    expect(refresh).toHaveBeenCalledTimes(1)
    expect(post).toHaveBeenCalledTimes(2)
    const [first, second] = bodies(post)
    expect(second).toEqual(first)
    expect(router.currentRoute.value.fullPath).toBe('/test/result?view=account&submitted=1')
  })

  it("복원에 실패하면 '로그인 후 진행'과 '비회원으로 계속'이 나오고, 고르기 전에는 제출하지 않는다", async () => {
    const auth = await loseLoginMidTest()
    vi.spyOn(auth, 'refresh').mockRejectedValue(REFRESH_FAILED)
    const { post } = servePostByLogin()

    await submit()

    expect(loginChoice().text()).toContain('로그인 후 진행')
    expect(loginChoice().text()).toContain('비회원으로 계속')
    expect(post).not.toHaveBeenCalled()
    expect(router.currentRoute.value.path).toBe('/test')
  })

  it('[다시 보내기]에서 복원에 실패해도 고르기 전에는 다시 보내지 않는다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    serveGets(async () => {
      throw new ApiError(404, 'RISK_PROFILE_RESULT_NOT_FOUND', [])
    })
    await mountPage()
    const post = vi.spyOn(http, 'post').mockImplementation(async () => {
      auth.clearAfterAuthFailure()
      throw new ApiError(401, 'AUTH_TOKEN_INVALID', [])
    })
    await runTest()
    vi.spyOn(auth, 'refresh').mockRejectedValue(REFRESH_FAILED)

    await buttonByText('다시 보내기')!.trigger('click')
    await flushPromises()

    expect(loginChoice().exists()).toBe(true)
    expect(post).toHaveBeenCalledTimes(1)
  })

  it('[비회원으로 계속]을 고르면 같은 시도와 같은 답으로 비회원 제출하고 탭에 결과를 남긴다', async () => {
    const auth = await loseLoginMidTest()
    vi.spyOn(auth, 'refresh').mockRejectedValue(REFRESH_FAILED)
    const { post, loggedInAtSubmit } = servePostByLogin()
    await submit()

    await buttonByText('비회원으로 계속')!.trigger('click')
    await flushPromises()

    expect(loggedInAtSubmit).toEqual([false])
    expect(post.mock.calls[0]![2]).toMatchObject({ authIndependent: true })
    const [body] = bodies(post)
    expect(body!.attemptId).toBe(startedAttemptId())
    expect(body!.answers).toEqual(ORDER.map((id) => ({ questionId: id, optionId: `${id}-1` })))
    expect(router.currentRoute.value.fullPath).toBe('/test/result')
    expect(readGuestResult()).toEqual(GUEST_RESULT)
  })

  it('[로그인 후 진행]은 진입 쿼리를 포함한 /test로 돌아오게 로그인 화면으로 가고, 시도를 탭에 남긴다', async () => {
    const auth = await loseLoginMidTest('/test?entry=share&ref=copy')
    vi.spyOn(auth, 'refresh').mockRejectedValue(REFRESH_FAILED)
    await submit()

    await buttonByText('로그인 후 진행')!.trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.returnTo).toBe('/test?entry=share&ref=copy')
    expect(JSON.parse(sessionStorage.getItem(PAUSED_KEY)!)).toEqual({
      attemptId: startedAttemptId(),
      questionVersion: 3,
      answers: Object.fromEntries(ORDER.map((id) => [id, `${id}-1`])),
      index: ORDER.length - 1,
      entry: { entryPath: 'share', channel: 'copy' },
    })
  })

  /** 남긴 시도 저장만 실패하게 하는 탭 저장소. failing을 끄면 다시 쓸 수 있다 */
  function failPausedAttemptSave() {
    const real = sessionStorage
    const control = { failing: true }
    vi.stubGlobal('sessionStorage', {
      getItem: (key: string) => real.getItem(key),
      removeItem: (key: string) => real.removeItem(key),
      clear: () => real.clear(),
      setItem: (key: string, value: string) => {
        if (control.failing && key === PAUSED_KEY)
          throw new DOMException('Storage quota exceeded', 'QuotaExceededError')
        real.setItem(key, value)
      },
    })
    return control
  }

  it('답을 탭에 남기지 못하면 화면에 머물고 같은 답으로 비회원 제출할 수 있다', async () => {
    const auth = await loseLoginMidTest('/test?entry=share&ref=copy')
    vi.spyOn(auth, 'refresh').mockRejectedValue(REFRESH_FAILED)
    const { post, loggedInAtSubmit } = servePostByLogin()
    await submit()
    vi.spyOn(console, 'error').mockImplementation(() => {})
    failPausedAttemptSave()

    await buttonByText('로그인 후 진행')!.trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test?entry=share&ref=copy')
    expect(loginChoice().text()).toContain('이 탭에 답변을 저장할 수 없어')
    expect(buttonByText('로그인 후 진행')).toBeDefined()
    expect(post).not.toHaveBeenCalled()

    await buttonByText('비회원으로 계속')!.trigger('click')
    await flushPromises()

    expect(loggedInAtSubmit).toEqual([false])
    const [body] = bodies(post)
    expect(body!.attemptId).toBe(startedAttemptId())
    expect(body!.answers).toEqual(ORDER.map((id) => ({ questionId: id, optionId: `${id}-1` })))
  })

  it('답을 탭에 남기지 못한 뒤 다시 [로그인 후 진행]으로 남기면 로그인 화면으로 간다', async () => {
    const auth = await loseLoginMidTest()
    vi.spyOn(auth, 'refresh').mockRejectedValue(REFRESH_FAILED)
    await submit()
    vi.spyOn(console, 'error').mockImplementation(() => {})
    const storage = failPausedAttemptSave()
    await buttonByText('로그인 후 진행')!.trigger('click')
    await flushPromises()

    storage.failing = false
    await buttonByText('로그인 후 진행')!.trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.path).toBe('/login')
    expect(JSON.parse(sessionStorage.getItem(PAUSED_KEY)!).attemptId).toBe(startedAttemptId())
  })

  /** [로그인 후 진행]으로 로그인 화면에 간다 */
  async function leaveToLogin(startPath = '/test?entry=share&ref=copy') {
    const auth = await loseLoginMidTest(startPath)
    vi.spyOn(auth, 'refresh').mockRejectedValue(REFRESH_FAILED)
    await submit()
    await buttonByText('로그인 후 진행')!.trigger('click')
    await flushPromises()
    vi.mocked(auth.refresh).mockRestore()
    return auth
  }

  it('로그인하고 돌아오면 떠난 문항에 답이 채워진 채 이어가고, [결과 보기]로 같은 시도를 회원 제출한다', async () => {
    const auth = await leaveToLogin()
    const attemptId = startedAttemptId()
    auth.setAccessToken('login-access')
    const { post, loggedInAtSubmit } = servePostByLogin()

    await remount('/test?entry=share&ref=copy')

    expect(questionText()).toBe('테스트 문항 q11')
    expect(selected()).toEqual([expect.stringContaining('q11 첫째 답')])
    await submit()
    expect(loggedInAtSubmit).toEqual([true])
    const [body] = bodies(post)
    expect(body).toMatchObject({ attemptId, entryPath: 'share', channel: 'copy' })
    expect(body!.answers).toHaveLength(ORDER.length)
    expect(router.currentRoute.value.fullPath).toBe('/test/result?view=account&submitted=1')
  })

  it('돌아와 문항 조회에 실패해도 다시 불러온 뒤 같은 시도와 답으로 제출한다', async () => {
    const auth = await leaveToLogin()
    const attemptId = startedAttemptId()
    auth.setAccessToken('login-access')
    const { post } = servePostByLogin()
    let questionsUnavailable = true
    vi.mocked(http.get).mockImplementation(async (url) => {
      if (url === '/api/v1/risk-profiles/questions' && questionsUnavailable) {
        throw new NetworkError('offline')
      }
      return { data: questionList() }
    })

    await remount()
    expect(wrapper.text()).toContain('답변은 남아 있어요.')

    questionsUnavailable = false
    await buttonByText('문항 다시 불러오기')!.trigger('click')
    await flushPromises()

    expect(questionText()).toBe('테스트 문항 q11')
    await submit()
    const [body] = bodies(post)
    expect(body!.attemptId).toBe(attemptId)
    expect(body!.answers).toEqual(ORDER.map((id) => ({ questionId: id, optionId: `${id}-1` })))
    expect(recorded().filter((e) => e.eventType === 'test_start')).toHaveLength(1)
  })

  it('이어갈 때는 테스트 시작을 다시 남기지 않는다', async () => {
    const auth = await leaveToLogin()
    auth.setAccessToken('login-access')
    servePostByLogin()

    await remount('/test?entry=share&ref=copy')
    await submit()

    expect(recorded().filter((e) => e.eventType === 'test_start')).toHaveLength(1)
  })

  it('카카오 로그인처럼 앱을 새로 띄워 로그인을 복원하는 중에 돌아와도 회원으로 이어 제출한다', async () => {
    const auth = await leaveToLogin()
    let finishRestore!: () => void
    vi.spyOn(auth, 'refresh').mockImplementation(
      () =>
        new Promise<string>((resolve) => {
          finishRestore = () => {
            auth.setAccessToken('kakao-access')
            resolve('kakao-access')
          }
        }),
    )
    void auth.restore()
    const { loggedInAtSubmit } = servePostByLogin()

    await remount()
    await submit()
    finishRestore()
    await flushPromises()

    expect(loginChoice().exists()).toBe(false)
    expect(loggedInAtSubmit).toEqual([true])
    expect(router.currentRoute.value.fullPath).toBe('/test/result?view=account&submitted=1')
  })

  it('로그인하지 않고 돌아오면 답은 이어가지만 [결과 보기]는 다시 고르게 하고 제출하지 않는다', async () => {
    const auth = await leaveToLogin()
    vi.spyOn(auth, 'refresh').mockRejectedValue(REFRESH_FAILED)
    const { post } = servePostByLogin()

    await remount('/test?entry=share&ref=copy')
    expect(questionText()).toBe('테스트 문항 q11')
    await submit()

    expect(loginChoice().exists()).toBe(true)
    expect(post).not.toHaveBeenCalled()
  })

  it('한 번 이어간 뒤 다른 화면에 갔다가 /test로 돌아오면 시작 화면이다', async () => {
    const auth = await leaveToLogin()
    auth.setAccessToken('login-access')
    await remount()
    expect(questionText()).toBe('테스트 문항 q11')

    await remount()

    expect(buttonByText('시작하기')).toBeDefined()
    expect(wrapper.find('[data-testid="question-text"]').exists()).toBe(false)
  })

  it('돌아왔을 때 문항 버전이 바뀌었으면 남긴 답을 버리고 시작 화면이다', async () => {
    const auth = await leaveToLogin()
    auth.setAccessToken('login-access')
    vi.spyOn(http, 'get').mockImplementation(async (url) => {
      if (url === MY_RESULT_PATH) throw new ApiError(404, 'RISK_PROFILE_RESULT_NOT_FOUND', [])
      return { data: questionList(4) }
    })

    await remount()

    expect(buttonByText('시작하기')).toBeDefined()
    expect(wrapper.find('[data-testid="question-text"]').exists()).toBe(false)
  })

  it('로그인하고 이어간 뒤 이 탭에서 로그아웃하면 복원 없이 비회원으로 제출된다', async () => {
    const auth = await leaveToLogin()
    auth.setAccessToken('login-access')
    await remount()
    auth.logout()
    await flushPromises()
    const refresh = vi.spyOn(auth, 'refresh')
    const { loggedInAtSubmit } = servePostByLogin()

    await submit()

    expect(refresh).not.toHaveBeenCalled()
    expect(loggedInAtSubmit).toEqual([false])
  })

  it('남긴 시도를 버리고 새로 시작한 비회원은 고르는 안내 없이 비회원으로 제출된다', async () => {
    const auth = await leaveToLogin()
    vi.spyOn(http, 'get').mockResolvedValue({ data: questionList(4) })
    await remount()
    const refresh = vi.spyOn(auth, 'refresh')
    const { loggedInAtSubmit } = servePostByLogin()

    await runTest()

    expect(refresh).not.toHaveBeenCalled()
    expect(loggedInAtSubmit).toEqual([false])
    expect(router.currentRoute.value.fullPath).toBe('/test/result')
  })

  it('문항 도중 로그아웃한 사용자는 복원을 시도하지 않고 비회원으로 제출된다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken('test-access')
    serveGets(async () => {
      throw new ApiError(404, 'RISK_PROFILE_RESULT_NOT_FOUND', [])
    })
    await mountPage()
    await clickStart()
    await answerFirst(ORDER.length - 1)
    auth.logout()
    await flushPromises()
    await choose(`${ORDER.at(-1)}-1`)
    const refresh = vi.spyOn(auth, 'refresh')
    const { loggedInAtSubmit } = servePostByLogin()

    await submit()

    expect(refresh).not.toHaveBeenCalled()
    expect(loggedInAtSubmit).toEqual([false])
    expect(router.currentRoute.value.fullPath).toBe('/test/result')
  })
})

describe('회원으로 확인한 제출 (#194)', () => {
  const loginChoice = () => wrapper.find('[data-testid="test-login-choice"]')

  /**
   * 결과 제출만 받는다. 회원 전용 요청은 HTTP 클라이언트처럼 보낼 때 토큰·세대를 보고 거절한다.
   * beforeFirstSend: 화면이 회원으로 확인한 뒤 요청이 나가기 직전에 일어나는 일
   */
  function serveMemberOnlyPost(
    beforeFirstSend: () => void,
    refresh?: () => { accessToken: string },
  ) {
    const loggedInAtSubmit: boolean[] = []
    let first = true
    const post = vi.spyOn(http, 'post').mockImplementation(async (url, _body, config) => {
      if (url === '/api/v1/auth/refresh' && refresh) return { data: refresh() }
      if (url !== SUBMIT_PATH) throw new ApiError(401, 'AUTH_REFRESH_INVALID', [])
      if (first) {
        first = false
        beforeFirstSend()
      }
      const auth = useAuthStore()
      const expected = config?.memberAuthGeneration
      if (expected !== undefined && (!auth.isLoggedIn || auth.generation !== expected)) {
        throw new MemberAuthLostError()
      }
      const loggedIn = !config?.authIndependent && auth.isLoggedIn
      loggedInAtSubmit.push(loggedIn)
      return { data: loggedIn ? MEMBER_RESULT : GUEST_RESULT }
    })
    return { post, loggedInAtSubmit }
  }
  const accessFor = (id: string) => `test.${btoa(JSON.stringify({ sub: id }))}.signature`

  async function mountAsMember(token = accessFor('1'), withAccountSwitchNavigation = false) {
    // 테스트마다 새 로그인 표식이 든 저장소로 시작한다. 저장소가 막힌 환경에서는 앞 테스트의 로그아웃이 막은
    // 복원 표식이 모듈 메모리에 남아, 같은 표식의 다음 로그인 복원이 나가지 않는다
    const stored = new Map<string, string>([['etf-auth-session-revision', crypto.randomUUID()]])
    vi.stubGlobal('localStorage', {
      getItem: (key: string) => stored.get(key) ?? null,
      setItem: (key: string, value: string) => void stored.set(key, value),
      removeItem: (key: string) => void stored.delete(key),
      clear: () => stored.clear(),
    })
    const auth = useAuthStore()
    auth.setAccessToken(token)
    serveGets(async () => {
      throw new ApiError(404, 'RISK_PROFILE_RESULT_NOT_FOUND', [])
    })
    await mountPage(Blank, '/test', InstantLoading, withAccountSwitchNavigation)
    return auth
  }

  it('회원으로 확인한 제출이 전송 전에 로그인이 지워지면 제출 요청을 보내지 않고 로그인 선택 안내를 띄운다', async () => {
    const auth = await mountAsMember()
    const { post, loggedInAtSubmit } = serveMemberOnlyPost(() => auth.clearAfterAuthFailure())

    await runTest()

    expect(post.mock.calls.filter(([url]) => url === SUBMIT_PATH)[0]![2]).toMatchObject({
      memberAuthGeneration: expect.any(Number),
    })
    expect(loggedInAtSubmit).toEqual([])
    expect(loginChoice().exists()).toBe(true)
    expect(readGuestResult()).toBeNull()
    expect(router.currentRoute.value.path).toBe('/test')
  })

  it('제출을 위한 복원 도중 로그아웃하면 전송하지 않고 같은 답변으로 진행 방법을 고르게 한다', async () => {
    const auth = await mountAsMember()
    const { post, loggedInAtSubmit } = serveMemberOnlyPost(
      () => auth.clearAfterAuthFailure(),
      () => {
        auth.logout()
        return { accessToken: accessFor('1') }
      },
    )

    await runTest()

    expect(post.mock.calls.some(([url]) => url === '/api/v1/auth/refresh')).toBe(true)
    expect(auth.isLoggedIn).toBe(false)
    expect(loggedInAtSubmit).toEqual([])
    expect(loginChoice().exists()).toBe(true)
    expect(router.currentRoute.value.path).toBe('/test')

    await buttonByText('비회원으로 계속')!.trigger('click')
    await flushPromises()

    const submits = post.mock.calls.filter(([url]) => url === SUBMIT_PATH)
    expect(submits).toHaveLength(2)
    expect(submits[1]![1]).toEqual(submits[0]![1])
    expect(loggedInAtSubmit).toEqual([false])
  })

  it('다른 계정 복원 이벤트가 와도 전역 이동 없이 답변을 유지하고 새 계정 저장을 확인한다', async () => {
    const auth = await mountAsMember(accessFor('1'), true)
    const { loggedInAtSubmit } = serveMemberOnlyPost(
      () => auth.clearAfterAuthFailure(),
      () => ({ accessToken: accessFor('2') }),
    )

    await runTest()

    expect(auth.memberId).toBe('2')
    expect(router.currentRoute.value.path).toBe('/test')
    expect(buttonByText('현재 계정에 저장')).toBeDefined()
    expect(loggedInAtSubmit).toEqual([])
  })

  it('현재 계정 저장 확인 중 또 다른 계정으로 바뀌어도 전역 이동 없이 답변을 유지하고 다시 확인한다', async () => {
    const auth = await mountAsMember(accessFor('1'), true)
    let account = '2'
    const { loggedInAtSubmit } = serveMemberOnlyPost(
      () => auth.clearAfterAuthFailure(),
      () => ({ accessToken: accessFor(account) }),
    )
    await runTest()
    expect(buttonByText('현재 계정에 저장')).toBeDefined()

    // 확인 화면을 보는 중 다른 탭에서 세 번째 계정으로 로그인한다
    account = '3'
    await auth.refresh()
    await flushPromises()

    expect(auth.memberId).toBe('3')
    expect(router.currentRoute.value.path).toBe('/test')
    await buttonByText('현재 계정에 저장')!.trigger('click')
    await flushPromises()
    expect(loggedInAtSubmit).toEqual([])
    expect(buttonByText('현재 계정에 저장')).toBeDefined()
  })

  it('복원을 기다리던 화면을 떠났다 새로 연 /test는 계정이 바뀌면 지금처럼 /etfs로 이동한다', async () => {
    const auth = await mountAsMember(accessFor('1'), true)
    let finishRefresh: (token: string) => void = () => {}
    let first = true
    vi.spyOn(http, 'post').mockImplementation(async (url, _body, config) => {
      if (url === '/api/v1/auth/refresh') {
        const token = await new Promise<string>((resolve) => (finishRefresh = resolve))
        return { data: { accessToken: token } }
      }
      if (first) {
        first = false
        auth.clearAfterAuthFailure()
      }
      const expected = config?.memberAuthGeneration
      if (expected !== undefined && (!auth.isLoggedIn || auth.generation !== expected)) {
        throw new MemberAuthLostError()
      }
      return { data: MEMBER_RESULT }
    })
    await runTest()

    // 복원을 기다리는 사이 다른 화면에 갔다가 /test를 새로 연다
    await router.push('/community')
    await flushPromises()
    await router.push('/test')
    await flushPromises()

    finishRefresh(accessFor('2'))
    await flushPromises()

    expect(auth.memberId).toBe('2')
    expect(router.currentRoute.value.path).toBe('/etfs')
  })

  it.each([
    ['다른 계정', accessFor('1'), accessFor('2')],
    ['확인할 수 없는 계정', 'unknown-access', 'unknown-access'],
  ])('%s이면 확인한 뒤 같은 답을 한 번만 전송한다', async (_label, initialToken, changedToken) => {
    const auth = await mountAsMember(initialToken)
    const { post, loggedInAtSubmit } = serveMemberOnlyPost(() => auth.setAccessToken(changedToken))

    await runTest()

    expect(loggedInAtSubmit).toEqual([])
    expect(post.mock.calls.filter(([url]) => url === SUBMIT_PATH)).toHaveLength(1)
    expect(router.currentRoute.value.path).toBe('/test')

    await buttonByText('현재 계정에 저장')!.trigger('click')
    await flushPromises()

    expect(loggedInAtSubmit).toEqual([true])
    const submits = post.mock.calls.filter(([url]) => url === SUBMIT_PATH)
    expect(submits).toHaveLength(2)
    const [first, second] = submits.map((c) => c[1] as SubmitBody)
    expect(second).toEqual(first)
    expect(router.currentRoute.value.fullPath).toBe('/test/result?view=account&submitted=1')
  })

  it('같은 계정이 돌아오면 확인 없이 같은 답을 한 번만 전송한다', async () => {
    const auth = await mountAsMember()
    const { post, loggedInAtSubmit } = serveMemberOnlyPost(() =>
      auth.setAccessToken(accessFor('1')),
    )

    await runTest()

    expect(loggedInAtSubmit).toEqual([true])
    const submits = post.mock.calls.filter(([url]) => url === SUBMIT_PATH)
    expect(submits).toHaveLength(2)
    expect(submits[1]![1]).toEqual(submits[0]![1])
    expect(buttonByText('현재 계정에 저장')).toBeUndefined()
  })

  it('확인 안내 뒤 계정이 다시 바뀌면 재확인 전에는 전송하지 않는다', async () => {
    const auth = await mountAsMember()
    const { loggedInAtSubmit } = serveMemberOnlyPost(() => auth.setAccessToken(accessFor('2')))
    await runTest()

    auth.setAccessToken(accessFor('3'))
    await buttonByText('현재 계정에 저장')!.trigger('click')
    await flushPromises()
    expect(loggedInAtSubmit).toEqual([])

    await buttonByText('현재 계정에 저장')!.trigger('click')
    await flushPromises()
    expect(loggedInAtSubmit).toEqual([true])
  })

  it('[비회원으로 계속]을 고른 제출은 로그인이 지워져도 회원 전용으로 보내지 않는다', async () => {
    const auth = await mountAsMember()
    const { post, loggedInAtSubmit } = serveMemberOnlyPost(() => auth.clearAfterAuthFailure())
    await runTest()

    await buttonByText('비회원으로 계속')!.trigger('click')
    await flushPromises()

    const submits = post.mock.calls.filter(([url]) => url === SUBMIT_PATH)
    expect(submits.at(-1)![2]).toMatchObject({ authIndependent: true })
    expect(submits.at(-1)![2]).not.toHaveProperty('memberAuthGeneration')
    expect(loggedInAtSubmit).toEqual([false])
    expect(router.currentRoute.value.fullPath).toBe('/test/result')
  })
})
