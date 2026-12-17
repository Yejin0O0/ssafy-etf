import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { useAuthStore } from '@/features/auth'
import router from '@/router'
import { ApiError, http } from '@/shared/api'
import BaseButton from '@/shared/components/BaseButton.vue'
import HomePage from './HomePage.vue'
import source from './HomePage.vue?raw'
import { appHeader } from '@/appHeader'

// 이 화면의 테스트는 /etfs로 가는지만 본다. 목록 화면(AI 추천 카드 포함)을 불러오느라 이동 확인이 늦어지지 않게 비운다
vi.mock('@/pages/EtfListPage.vue', () => ({ default: { render: () => null } }))

// 테스트용 오늘의 INDEX 세트 (features/etf 안쪽 파일이라 페이지 테스트에서는 같은 모양을 따로 둔다)
const item = (
  homeIndex: string,
  ticker: string | null,
  name: string | null,
  assetClass: string | null,
  region: string | null,
) => ({ homeIndex, ticker, name, assetClass, region, missingReasons: {} })
const SET = {
  baseDate: '2026-12-09',
  items: [
    item('US_MARKET', '360750', 'TIGER 미국S&P500', 'STOCK', 'US'),
    item('SEMICONDUCTOR', '091160', 'KODEX 반도체', 'STOCK', 'DOMESTIC'),
    item('COVERED_CALL', null, null, null, null),
    item('DOMESTIC_BOND', '114260', 'KODEX 국고채3년', 'BOND', 'DOMESTIC'),
    item('REITS', '329200', 'TIGER 리츠부동산인프라', 'REAL_ESTATE', 'DOMESTIC'),
    item('DOMESTIC_MARKET', '069500', 'KODEX 200', 'STOCK', 'DOMESTIC'),
  ],
}

let wrapper: VueWrapper
beforeEach(async () => {
  setActivePinia(createPinia())
  vi.spyOn(http, 'get').mockResolvedValue({ data: SET })
  await router.replace('/')
})
afterEach(() => {
  wrapper?.unmount()
  vi.restoreAllMocks()
})

async function mountPage() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  wrapper = mount(HomePage, {
    global: { plugins: [router, [VueQueryPlugin, { queryClient }], appHeader] },
    attachTo: document.body,
  })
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
    // 헤더의 로그인 버튼도 BaseButton이므로 본문 버튼만 본다
    const labels = w
      .findAllComponents(BaseButton)
      .filter((b) => b.element.closest('main'))
      .map((b) => b.text())
    expect(labels).toEqual(['ETF 탐색하기 →', '투자 스타일 알아보기'])
  })

  it('주 버튼 ETF 탐색하기 → 를 누르면 /etfs로 간다', async () => {
    const w = await mountPage()
    const link = w.findAll('a').find((a) => a.text() === 'ETF 탐색하기 →')
    expect(link?.attributes('href')).toBe('/etfs')
    await link!.trigger('click')
    await vi.waitFor(() => expect(router.currentRoute.value.path).toBe('/etfs'))
  })

  it('헤더에 ETF 목록 화면과 같은 ETF 검색창이 있다 (MVP-S01)', async () => {
    const w = await mountPage()
    expect(w.get('header input[role="combobox"]').attributes('aria-label')).toBe(
      'ETF 이름이나 원하는 조건으로 검색',
    )
  })

  it('검색창에 글자가 있는 채로 Enter를 누르면 검색어를 붙여 ETF 목록 화면으로 간다 (MVP-S01)', async () => {
    const list = {
      items: [],
      baseDate: null,
      page: { number: 0, size: 5, hasNext: false, totalCount: 0 },
    }
    vi.spyOn(http, 'get').mockImplementation(async (url) => ({
      data: url === '/api/v1/etfs/search-suggestions' ? list : SET,
    }))
    const w = await mountPage()
    const input = w.get('header input[role="combobox"]')
    await input.setValue('반도체')
    await input.trigger('keydown', { key: 'Enter' })
    await vi.waitFor(() => expect(router.currentRoute.value.path).toBe('/etfs'))
    expect(router.currentRoute.value.query).toEqual({ q: '반도체' })
  })

  it('검색창이 빈칸이면 Enter를 눌러도 그대로다 (MVP-S01)', async () => {
    const w = await mountPage()
    await w.get('header input[role="combobox"]').trigger('keydown', { key: 'Enter' })
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/')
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

  it('캐러셀에 오늘의 INDEX 세트 6장을 그린다 (MVP-H02)', async () => {
    const w = await mountPage()
    expect(http.get).toHaveBeenCalledWith('/api/v1/home/etf-index', expect.anything())
    expect(w.findAll('[data-testid="etf-index-card"]')).toHaveLength(6)
  })

  it('히어로 카드 요약은 지금 보이는 카드의 ETF 이름·분류·종목코드다', async () => {
    const w = await mountPage()
    const summary = () => w.get('[data-testid="hero-card-summary"]').text()
    expect(summary()).toContain('TIGER 미국S&P500')
    expect(summary()).toContain('주식·미국')
    expect(summary()).toContain('360750')
    await w.get('[data-testid="etf-index-card"][data-position="next"]').trigger('click')
    expect(summary()).toContain('KODEX 반도체')
    expect(summary()).toContain('091160')
  })

  it('대표 ETF가 없는 카드면 히어로 요약도 대표 없음을 알린다', async () => {
    const w = await mountPage()
    const next = () => w.get('[data-testid="carousel-next-area"]').trigger('click')
    await next()
    await next()
    expect(w.get('[data-testid="hero-card-summary"]').text()).toContain(
      '오늘은 대표 ETF가 없습니다',
    )
  })

  it('캐러셀을 넘겨도 주소는 그대로다', async () => {
    const w = await mountPage()
    await w.get('[data-testid="carousel-next-area"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/')
  })

  it('메인 카드를 누르면 그 ETF 상세로 간다', async () => {
    const w = await mountPage()
    expect(w.find('a[href="/etf/360750"]').exists()).toBe(true)
  })

  it('캐러셀을 불러오지 못해도 히어로와 CTA는 그대로다', async () => {
    vi.mocked(http.get).mockRejectedValue(new ApiError(500, 'INTERNAL_ERROR', []))
    const w = await mountPage()
    expect(w.get('[data-testid="home-carousel"]').text()).toContain(
      '오늘의 ETF를 불러오지 못했어요',
    )
    expect(w.find('h1').text()).toBe('나에게 맞는 ETF를 찾다')
    expect(w.find('a[href="/etfs"]').exists()).toBe(true)
    expect(w.find('a[href="/test"]').exists()).toBe(true)
  })

  it('랜딩 뼈대의 플레이스홀더 TODO가 남지 않는다', () => {
    expect(source).not.toContain('TODO(MVP-H02')
    expect(source).not.toContain('준비 중')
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

  // 헤더의 계정 영역(로그인 버튼·닉네임 메뉴)만 다르고 랜딩 본문은 같다 (MVP-H03)
  it('로그인 여부와 관계없이 본문은 같은 화면이다', async () => {
    const snapshot = (w: VueWrapper) => ({
      text: w.get('main').text(),
      links: w
        .get('main')
        .findAll('a')
        .map((a) => a.attributes('href')),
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

  it('모바일에서는 히어로 → 캐러셀 → 고지 순으로 한 칼럼에 쌓고, 두 칼럼은 데스크탑에서만 쓴다 (#84)', async () => {
    const w = await mountPage()
    const row = w.get('[data-testid="home-hero-row"]')
    expect(row.classes()).toContain('grid-cols-1')
    expect(row.classes()).toContain('desktop:grid-cols-2')
    const hero = w.get('#home-title').element
    const carousel = w.get('[data-testid="home-carousel"]').element
    const notice = w.findAll('p').find((p) => p.text().includes('시연용 데이터'))!.element
    expect(hero.compareDocumentPosition(carousel) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    expect(carousel.compareDocumentPosition(notice) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
  })

  it('모바일에서 CTA 두 개는 폭 가득 붙여 쌓고, 캐릭터는 주 버튼 위에 앉는다 (#84)', async () => {
    const w = await mountPage()
    const row = w.get('[data-testid="hero-cta-row"]')
    expect(row.classes()).toEqual(expect.arrayContaining(['grid', 'gap-3', 'desktop:flex']))
    for (const link of row.findAll('a')) {
      expect(link.classes()).toEqual(expect.arrayContaining(['w-full', 'desktop:w-auto']))
    }
    // 모바일 캐릭터는 주 버튼 쪽에만 있고 데스크탑에서는 숨는다
    const mobile = w.get('[data-testid="hero-character-mobile"]')
    expect(mobile.element.parentElement!.querySelector('a')!.getAttribute('href')).toBe('/etfs')
    expect(mobile.classes()).toContain('desktop:hidden')
    // 서브 버튼 캐릭터는 데스크탑에서만 보인다
    for (const id of ['hero-character-rest', 'hero-character-wave']) {
      expect(w.get(`[data-testid="${id}"]`).classes()).toEqual(
        expect.arrayContaining(['hidden', 'desktop:block']),
      )
    }
  })
})
