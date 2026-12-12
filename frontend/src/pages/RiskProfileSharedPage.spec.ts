import { afterEach, describe, expect, it } from 'vitest'
import { defineComponent, h } from 'vue'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter, RouterView, type Router } from 'vue-router'
import { findProfileTypeContent } from '@/features/risk-profile'
import RiskProfileSharedPage from './RiskProfileSharedPage.vue'

// 공유 화면 (MVP-T09). 보낸 사람의 유형과 태그만 링크로 정해진다
const Start = defineComponent({
  render: () => h('p', { 'data-testid': 'test-start' }, '시작 화면'),
})

let wrapper: VueWrapper
let router: Router

afterEach(() => wrapper?.unmount())

async function openAt(path: string) {
  router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/test', component: Start },
      { path: '/test/shared/:code', component: RiskProfileSharedPage },
    ],
  })
  await router.push(path)
  wrapper = mount(defineComponent({ render: () => h(RouterView) }), {
    global: { plugins: [router] },
  })
  await flushPromises()
}

const text = (testId: string) => wrapper.get(`[data-testid="${testId}"]`).text()
const tags = () => wrapper.findAll('[data-testid="shared-tag"]').map((t) => t.text())

describe('공유 화면 (MVP-T09)', () => {
  it("말풍선 '나는 이런 투자자래!'와 유형 이름·태그 2개가 나온다", async () => {
    await openAt('/test/shared/S-M-I?period=lt1y&topic=ai&ref=share')

    expect(text('shared-bubble')).toBe('나는 이런 투자자래!')
    expect(text('shared-type-name')).toBe('차곡차곡 수집가')
    expect(tags()).toEqual(['#1년_안에_쓸_돈', '#AI_기술_관심'])
  })

  it('보낸 사람의 근거·후보·답변은 보여 주지 않는다', async () => {
    await openAt('/test/shared/S-M-I?period=lt1y&topic=ai&ref=share')

    expect(wrapper.find('[data-testid="result-reasons"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="result-axis-card"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="result-share"]').exists()).toBe(false)
  })

  it('결과 페이지와 같은 한마디·설명(ETF 성격 안내)이 나오고, ETF 상품 카드나 상세 링크는 없다', async () => {
    await openAt('/test/shared/D-T-G?period=gt3y&topic=semiconductor&ref=copy')
    const content = findProfileTypeContent('D-T-G')!

    expect(text('shared-tagline')).toBe(content.tagline)
    expect(text('shared-description')).toBe(content.description)
    expect(wrapper.findAll('a[href^="/etf/"]')).toHaveLength(0)
    expect(wrapper.text()).not.toMatch(/\d{6}/)
  })

  it('period가 모르는 값이면 투자 기간 태그만 빠지고 나머지는 그대로다', async () => {
    await openAt('/test/shared/D-T-G?period=10y&topic=battery')

    expect(text('shared-type-name')).toBe('느긋한 탐험가')
    expect(tags()).toEqual(['#2차전지_관심'])
  })

  it('period·topic이 없으면 태그 없이 유형 이름만 나온다', async () => {
    await openAt('/test/shared/D-T-G')

    expect(text('shared-type-name')).toBe('느긋한 탐험가')
    expect(tags()).toEqual([])
  })

  it('유형 코드가 잘못되면 시작 화면으로 간다', async () => {
    await openAt('/test/shared/X-Y-Z?period=lt1y')

    expect(router.currentRoute.value.fullPath).toBe('/test')
    expect(wrapper.find('[data-testid="test-start"]').exists()).toBe(true)
  })

  it('같은 링크를 다시 열면 같은 유형과 태그가 나온다', async () => {
    const link = '/test/shared/S-T-G?period=gt3y&topic=any&ref=copy'
    await openAt(link)
    const first = [text('shared-type-name'), ...tags()]
    wrapper.unmount()

    await openAt(link)

    expect([text('shared-type-name'), ...tags()]).toEqual(first)
  })

  it('[나도 하러 가기]는 진입 경로 share와 ref를 붙여 시작 화면으로 간다', async () => {
    await openAt('/test/shared/S-M-I?period=lt1y&topic=ai&ref=copy')

    await wrapper.get('[data-testid="shared-start"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test?entry=share&ref=copy')
  })

  it('ref가 없거나 모르는 값이면 [나도 하러 가기]는 ref 없이 entry=share만 붙인다', async () => {
    await openAt('/test/shared/S-M-I?ref=kakao')

    await wrapper.get('[data-testid="shared-start"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/test?entry=share')
  })
})
