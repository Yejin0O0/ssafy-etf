import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '@/features/auth'
import router from '@/router'
import BaseButton from '@/shared/components/BaseButton.vue'
import HomePage from './HomePage.vue'

let wrapper: VueWrapper
beforeEach(async () => {
  setActivePinia(createPinia())
  await router.replace('/')
})
afterEach(() => wrapper?.unmount())

async function mountPage() {
  wrapper = mount(HomePage, { global: { plugins: [router] }, attachTo: document.body })
  await flushPromises()
  return wrapper
}

describe('HomePage (MVP-H01)', () => {
  it('히어로에 키커·타이틀·수평선·카드 요약 자리·캐릭터를 보여준다', async () => {
    const w = await mountPage()
    expect(w.text()).toContain('ETF INDEX · 대표 ETF 하나씩 살펴보기')
    expect(w.find('h1').text()).toBe('나에게 맞는 ETF를 찾다')
    expect(w.find('hr').exists()).toBe(true)
    expect(w.find('[data-testid="hero-card-summary"]').exists()).toBe(true)
    // 캐릭터는 장식이다 (디자인 시스템)
    for (const img of w.findAll('img')) {
      expect(img.attributes('alt')).toBe('')
      expect(img.attributes('aria-hidden')).toBe('true')
    }
  })

  it('서브 버튼 위 캐릭터는 평소 빼꼼, 버튼에 마우스나 포커스가 가면 손을 흔든다', async () => {
    const w = await mountPage()
    const group = w.get('[data-testid="test-cta"]')
    expect(group.classes()).toContain('group')
    expect(group.find('a').attributes('href')).toBe('/test')
    const rest = group.get('img[data-testid="hero-character-rest"]')
    const wave = group.get('img[data-testid="hero-character-wave"]')
    expect(rest.attributes('src')).toContain('peek-peek')
    expect(wave.attributes('src')).toContain('peek-wave')
    expect(rest.classes()).toEqual(
      expect.arrayContaining(['group-hover:opacity-0', 'group-focus-within:opacity-0']),
    )
    expect(wave.classes()).toEqual(
      expect.arrayContaining([
        'opacity-0',
        'group-hover:opacity-100',
        'group-focus-within:opacity-100',
      ]),
    )
  })

  it('캐릭터는 평소 가끔 들썩이고, 손을 흔들 땐 계속 살랑인다. 움직임 줄이기 설정이면 멈춘다', async () => {
    const w = await mountPage()
    const rest = w.get('img[data-testid="hero-character-rest"]')
    const wave = w.get('img[data-testid="hero-character-wave"]')
    expect(rest.classes()).toEqual(
      expect.arrayContaining(['motion-safe:animate-peek-idle', 'group-hover:animate-none']),
    )
    expect(wave.classes()).toContain('group-hover:motion-safe:animate-peek-wave')
    expect(wave.classes()).toContain('group-focus-within:motion-safe:animate-peek-wave')
  })

  it('두 CTA는 공통 버튼(BaseButton)으로 그린다', async () => {
    const w = await mountPage()
    const labels = w.findAllComponents(BaseButton).map((b) => b.text())
    expect(labels).toEqual(['ETF 탐색하기 →', '투자 스타일 알아보기'])
  })

  it('주 버튼 ETF 탐색하기 → 를 누르면 /etfs로 간다', async () => {
    const w = await mountPage()
    const link = w.findAll('a').find((a) => a.text() === 'ETF 탐색하기 →')
    expect(link?.attributes('href')).toBe('/etfs')
    await link!.trigger('click')
    await vi.waitFor(() => expect(router.currentRoute.value.path).toBe('/etfs'))
  })

  it('서브 버튼 투자 스타일 알아보기를 누르면 /test로 간다', async () => {
    const w = await mountPage()
    const link = w.findAll('a').find((a) => a.text() === '투자 스타일 알아보기')
    expect(link?.attributes('href')).toBe('/test')
    await link!.trigger('click')
    await vi.waitFor(() => expect(router.currentRoute.value.name).toBe('risk-profile-test'))
  })

  it('주 버튼은 하나이고 잉크 바탕이다', async () => {
    const w = await mountPage()
    const primary = w.findAll('a.bg-ink')
    expect(primary).toHaveLength(1)
    expect(primary[0]!.text()).toBe('ETF 탐색하기 →')
    expect(primary[0]!.classes()).toContain('text-white')
  })

  it('캐러셀 자리에 준비 중 플레이스홀더를 보여준다', async () => {
    const w = await mountPage()
    expect(w.find('[data-testid="home-carousel"]').text()).toContain('오늘의 ETF INDEX 준비 중')
  })

  it('첫 화면 높이를 채우고 히어로·캐러셀을 세로 가운데에 둔다', async () => {
    const w = await mountPage()
    expect(w.get('main').classes()).toContain('flex-1')
    expect(w.get('[data-testid="home-hero-row"]').classes()).toContain('my-auto')
  })

  it('하단에 시연용 데이터 고지를 보여준다', async () => {
    const w = await mountPage()
    expect(w.text()).toContain('상품명은 실제 ETF, 가격·수익률 등 숫자는 시연용 데이터예요')
  })

  it('로그인 여부와 관계없이 같은 화면이다', async () => {
    const snapshot = (w: VueWrapper) => ({
      text: w.text(),
      links: w.findAll('a').map((a) => a.attributes('href')),
    })
    const guest = snapshot(await mountPage())
    wrapper.unmount()
    useAuthStore().setAccessToken('access')
    expect(snapshot(await mountPage())).toEqual(guest)
  })

  it('임의 값 클래스(bg-[#...] 등)를 쓰지 않는다', async () => {
    const w = await mountPage()
    expect(w.html()).not.toMatch(/\[#[0-9a-fA-F]{3,8}\]|(text|rounded)-\[[0-9]/)
  })
})
