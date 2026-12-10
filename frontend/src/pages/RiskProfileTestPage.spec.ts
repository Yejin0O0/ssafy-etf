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
