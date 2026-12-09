import { nextTick } from 'vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { mount, RouterLinkStub, type VueWrapper } from '@vue/test-utils'

import { homeEtfIndexFixture } from '../homeIndexFixture'
import EtfIndexCarousel from './EtfIndexCarousel.vue'

const items = homeEtfIndexFixture.items
let wrapper: VueWrapper
afterEach(() => {
  wrapper?.unmount()
  vi.useRealTimers()
})

function render(props: Record<string, unknown> = {}) {
  wrapper = mount(EtfIndexCarousel, {
    props: {
      items,
      isPending: false,
      isError: false,
      index: 0,
      'onUpdate:index': (i: number) => wrapper.setProps({ index: i }),
      ...props,
    },
    global: { stubs: { RouterLink: RouterLinkStub } },
    attachTo: document.body,
  })
  return wrapper
}
const current = () => wrapper.get('[data-testid="etf-index-card"][data-position="current"]')
const counter = () => wrapper.get('[data-testid="carousel-counter"]').text()

describe('EtfIndexCarousel (MVP-H02)', () => {
  it('오늘의 INDEX 세트 6장을 그리고 진행 표시를 NN / 06으로 보여준다', () => {
    render()
    expect(wrapper.findAll('[data-testid="etf-index-card"]')).toHaveLength(6)
    expect(counter()).toBe('01 / 06')
  })

  it('카드에 분류·종목코드·홈 INDEX 이름·한 줄 설명·상세 보기를 담는다', () => {
    render()
    const card = current()
    expect(card.text()).toContain('주식·미국')
    expect(card.text()).toContain('360750')
    expect(card.text()).toContain('미국 대표지수')
    expect(card.text()).toContain('상세 보기')
  })

  it('메인 카드는 그 ETF 상세(/etf/{종목코드})로 가는 링크다', () => {
    render()
    expect(current().getComponent(RouterLinkStub).props('to')).toBe('/etf/360750')
  })

  it('인접 카드를 누르면 이전·다음 카드로 넘어간다', async () => {
    render()
    await wrapper.get('[data-testid="etf-index-card"][data-position="next"]').trigger('click')
    expect(counter()).toBe('02 / 06')
    await wrapper.get('[data-testid="etf-index-card"][data-position="prev"]').trigger('click')
    expect(counter()).toBe('01 / 06')
  })

  it('브래킷 안 좌반·우반 여백을 누르면 이전·다음 카드로 넘어간다', async () => {
    render()
    await wrapper.get('[data-testid="carousel-next-area"]').trigger('click')
    expect(counter()).toBe('02 / 06')
    await wrapper.get('[data-testid="carousel-prev-area"]').trigger('click')
    expect(counter()).toBe('01 / 06')
  })

  it('처음 카드에서 이전으로 가면 마지막 카드로 돈다', async () => {
    render()
    await wrapper.get('[data-testid="carousel-prev-area"]').trigger('click')
    expect(counter()).toBe('06 / 06')
  })

  it('캐러셀에 포커스가 있을 때 좌우 방향키로 넘긴다', async () => {
    render()
    const region = wrapper.get('[data-testid="home-carousel"]')
    expect(region.attributes('tabindex')).toBe('0')
    await region.trigger('keydown', { key: 'ArrowRight' })
    await region.trigger('keydown', { key: 'ArrowRight' })
    expect(counter()).toBe('03 / 06')
    await region.trigger('keydown', { key: 'ArrowLeft' })
    expect(counter()).toBe('02 / 06')
  })

  it('50px 넘게 끌거나 밀면 넘기고, 그보다 짧으면 넘기지 않는다', async () => {
    render()
    const stage = wrapper.get('[data-testid="carousel-stage"]')
    await stage.trigger('pointerdown', { clientX: 300, pointerId: 1 })
    await stage.trigger('pointerup', { clientX: 230, pointerId: 1 })
    expect(counter()).toBe('02 / 06')
    await stage.trigger('pointerdown', { clientX: 200, pointerId: 1 })
    await stage.trigger('pointerup', { clientX: 260, pointerId: 1 })
    expect(counter()).toBe('01 / 06')
    await stage.trigger('pointerdown', { clientX: 200, pointerId: 1 })
    await stage.trigger('pointerup', { clientX: 170, pointerId: 1 })
    expect(counter()).toBe('01 / 06')
  })

  it('끌어서 넘긴 직후의 클릭은 상세 이동으로 쓰지 않는다', async () => {
    render()
    const stage = wrapper.get('[data-testid="carousel-stage"]')
    await stage.trigger('pointerdown', { clientX: 300, pointerId: 1 })
    await stage.trigger('pointerup', { clientX: 200, pointerId: 1 })
    const click = new MouseEvent('click', { bubbles: true, cancelable: true })
    current().element.dispatchEvent(click)
    expect(click.defaultPrevented).toBe(true)
  })

  it('저절로 넘어가지 않는다', async () => {
    vi.useFakeTimers()
    render()
    vi.advanceTimersByTime(60_000)
    await wrapper.vm.$nextTick()
    expect(counter()).toBe('01 / 06')
  })

  it('대표 ETF가 없는 카드는 안내 문구를 보이고 상세로 가지 않는다', () => {
    render({ index: 2 })
    expect(current().text()).toContain('오늘은 대표 ETF가 없습니다')
    expect(current().text()).toContain('커버드콜')
    expect(current().findComponent(RouterLinkStub).exists()).toBe(false)
    expect(current().text()).not.toContain('상세 보기')
  })

  it('불러오는 중에는 자리를 잡아 두고 바쁨 표시를 한다', () => {
    render({ items: undefined, isPending: true })
    expect(wrapper.get('[data-testid="home-carousel"]').attributes('aria-busy')).toBe('true')
  })

  it('불러오지 못하면 캐러셀 자리에 안내와 다시 시도 버튼을 보인다', async () => {
    const onRetry = vi.fn<() => void>()
    render({ items: undefined, isError: true, onRetry })
    expect(wrapper.text()).toContain('오늘의 ETF를 불러오지 못했어요')
    await wrapper.get('button').trigger('click')
    expect(onRetry).toHaveBeenCalled()
  })

  it('넘길 때 화면 읽기 도구에 현재 카드를 알린다', async () => {
    render()
    await wrapper.get('[data-testid="carousel-next-area"]').trigger('click')
    expect(wrapper.get('[aria-live="polite"]').text()).toBe('02 / 06 반도체')
  })

  it('카드 위 선택됨 배지가 지금 카드의 홈 INDEX 이름으로 바뀐다', async () => {
    render()
    const badge = () => wrapper.get('[data-testid="carousel-badge"]').text()
    expect(badge()).toBe('선택됨 · 미국 대표지수')
    await wrapper.get('[data-testid="carousel-next-area"]').trigger('click')
    expect(badge()).toBe('선택됨 · 반도체')
  })

  it('옆 카드는 키보드로도 앞으로 가져올 수 있다', async () => {
    render()
    const next = wrapper.get('[data-testid="etf-index-card"][data-position="next"]')
    expect(next.attributes('role')).toBe('button')
    expect(next.attributes('tabindex')).toBe('0')
    await next.trigger('keydown', { key: 'Enter' })
    expect(counter()).toBe('02 / 06')
  })

  it('메인 카드 안의 상세 링크에서 누른 Enter는 막지 않는다', async () => {
    render()
    const current = wrapper.get('[data-testid="etf-index-card"][data-position="current"]')
    const event = new KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true })
    current.element.dispatchEvent(event)
    expect(event.defaultPrevented).toBe(false)
    expect(counter()).toBe('01 / 06')
  })

  it('무대 밖에서 놓은 드래그도 넘긴다', async () => {
    render()
    await wrapper
      .get('[data-testid="carousel-stage"]')
      .trigger('pointerdown', { clientX: 300, pointerId: 1 })
    window.dispatchEvent(new PointerEvent('pointerup', { clientX: 100, pointerId: 1 }))
    await nextTick()
    expect(counter()).toBe('02 / 06')
  })

  it('두 번째 손가락이 닿아도 첫 손가락의 끌기 거리로만 판단한다', async () => {
    render()
    const stage = wrapper.get('[data-testid="carousel-stage"]')
    await stage.trigger('pointerdown', { clientX: 300, pointerId: 1 })
    await stage.trigger('pointerdown', { clientX: 180, pointerId: 2 })
    await stage.trigger('pointerup', { clientX: 300, pointerId: 1 })
    expect(counter()).toBe('01 / 06')
  })

  it('상세 링크에서 방향키로 넘기면 포커스가 캐러셀로 옮겨 간다', async () => {
    render()
    const link = wrapper.get('[data-testid="etf-index-card"][data-position="current"] a')
    ;(link.element as HTMLElement).focus()
    await link.trigger('keydown', { key: 'ArrowRight' })
    expect(counter()).toBe('02 / 06')
    expect(document.activeElement).toBe(wrapper.get('[data-testid="home-carousel"]').element)
  })

  describe('화면 폭에 맞춘 크기 (MVP-H02, #84)', () => {
    // 무대 자리 폭과 화면 높이, desktop 구간 여부를 흉내 낸다
    function viewport(width: number, height: number, desktop: boolean) {
      vi.spyOn(HTMLElement.prototype, 'clientWidth', 'get').mockReturnValue(width)
      vi.stubGlobal('innerHeight', height)
      vi.stubGlobal(
        'matchMedia',
        vi.fn((query: string) => ({
          matches: desktop && query.includes('min-width'),
          media: query,
        })),
      )
    }
    afterEach(() => {
      vi.restoreAllMocks()
      vi.unstubAllGlobals()
    })
    const px = (el: Element) => parseFloat((el as HTMLElement).style.width)
    const stageBox = () => wrapper.get('[data-testid="carousel-stage"]').element.parentElement!
    const progress = () => wrapper.get('[data-testid="carousel-progress"]').element

    it('모바일에서는 화면 높이가 낮아도 자리 폭에 맞춘다', async () => {
      viewport(343, 500, false)
      render()
      await nextTick()
      expect(px(stageBox())).toBeCloseTo(343, 0)
      expect(px(progress())).toBeLessThanOrEqual(343)
    })

    it('320px 폭에서도 무대가 자리 밖으로 나가지 않는다', async () => {
      viewport(288, 640, false)
      render()
      await nextTick()
      expect(px(stageBox())).toBeLessThanOrEqual(288)
    })

    it('데스크탑에서는 지금처럼 화면 높이에도 맞춰 줄인다', async () => {
      viewport(800, 600, true)
      render()
      await nextTick()
      expect(px(stageBox())).toBeCloseTo((585 * 400) / 609, 0)
    })

    it('터치로 70px 밀면 넘어간다', async () => {
      viewport(343, 700, false)
      render()
      const stage = wrapper.get('[data-testid="carousel-stage"]')
      await stage.trigger('pointerdown', { clientX: 250, pointerId: 7, pointerType: 'touch' })
      await stage.trigger('pointerup', { clientX: 180, pointerId: 7, pointerType: 'touch' })
      expect(counter()).toBe('02 / 06')
    })

    it('캐러셀 위에서 세로로 밀면 페이지가 스크롤되게 둔다', () => {
      render()
      expect(wrapper.get('[data-testid="carousel-stage"]').classes()).toContain('touch-pan-y')
    })

    it('자리 폭이 아직 0이면 무대를 접지 않는다', async () => {
      viewport(0, 700, false)
      render()
      await nextTick()
      expect(px(stageBox())).toBeGreaterThan(0)
    })
  })
})
