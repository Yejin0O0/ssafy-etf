import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h } from 'vue'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter, RouterView, type Router } from 'vue-router'
import { http } from '@/shared/api'
import RiskProfileTestPage from './RiskProfileTestPage.vue'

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

let wrapper: VueWrapper
let router: Router
let queries: QueryClient

beforeEach(() => {
  setActivePinia(createPinia())
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
})
afterEach(() => {
  wrapper?.unmount()
  queries.clear()
  sessionStorage.clear()
  vi.restoreAllMocks()
})

async function mountPage() {
  router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/test', component: RiskProfileTestPage },
      { path: '/test/result', component: Blank },
      { path: '/:other(.*)*', component: Blank },
    ],
  })
  await router.push('/test')
  wrapper = mount(defineComponent({ render: () => h(RouterView) }), {
    global: { plugins: [router, [VueQueryPlugin, { queryClient: queries }]] },
  })
  await flushPromises()
}

const buttonByText = (text: string) =>
  wrapper.findAll('button').find((b) => b.text().includes(text))

async function clickStart() {
  await buttonByText('시작하기')!.trigger('click')
  await flushPromises()
}

const questionText = () => wrapper.get('[data-testid="question-text"]').text()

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
