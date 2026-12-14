import { beforeEach, describe, expect, it, vi } from 'vitest'
import { computed, ref, type Ref } from 'vue'
import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'

import { ApiError } from '@/shared/api'
import type { EtfDetail } from '@/features/etf'
import EtfDetailPage from './EtfDetailPage.vue'

const { mockRouter, mockToast } = vi.hoisted(() => ({
  mockRouter: { push: vi.fn<() => void>(), replace: vi.fn<() => void>() },
  mockToast: { show: vi.fn<(msg: string) => number>() },
}))

vi.mock('@/features/etf', async () => {
  const actual = await vi.importActual<typeof import('@/features/etf')>('@/features/etf')
  return { ...actual, useEtfDetail: vi.fn<typeof actual.useEtfDetail>() }
})

vi.mock('vue-router', async () => {
  const actual = await vi.importActual<typeof import('vue-router')>('vue-router')
  return {
    ...actual,
    useRoute: () => ({ params: { ticker: '000000' } }),
    useRouter: () => mockRouter,
  }
})

vi.mock('@/shared/composables/useToast', () => ({ useToast: () => mockToast }))

import { useEtfDetail } from '@/features/etf'

const baseEtf: EtfDetail = {
  ticker: '000000',
  name: '테스트ETF',
  issuer: '테스트운용',
  indexName: '테스트지수',
  assetClass: 'STOCK',
  region: 'US',
  themes: ['반도체'],
  currencyHedged: true,
  listedDate: '2020-01-02',
  listingStatus: 'LISTED',
  delistedOn: null,
  price: {
    closePrice: 10000,
    changeRate: 0.0123,
    netAssets: 500_000_000_000,
    stale: false,
    baseDate: '2026-12-10',
    source: 'KRX',
    delayed: false,
  },
  returns: {
    oneMonth: 0.01,
    threeMonth: 0.03,
    oneYear: 0.12,
    twoYear: 0.2,
    baseDate: '2026-12-10',
    source: 'ETFRO',
    delayed: false,
  },
  holdings: {
    items: [
      { rank: 1, name: '테스트종목A', weight: 0.2, cashOrDerivative: false },
      { rank: 2, name: '테스트현금', weight: null, cashOrDerivative: true },
    ],
    baseDate: '2026-12-04',
    source: 'ETFRO',
    delayed: false,
  },
  missingReasons: {},
}

// 상장폐지는 수익률 값과 기준일이 모두 비어 온다
const delistedReturns: EtfDetail['returns'] = {
  oneMonth: null,
  threeMonth: null,
  oneYear: null,
  twoYear: null,
  baseDate: null,
  source: 'ETFRO',
  delayed: false,
}

function mountWith(etf: EtfDetail | Ref<EtfDetail> | null, { error = null as Error | null } = {}) {
  const currentError = ref(error)
  vi.mocked(useEtfDetail).mockReturnValue({
    data: ref(etf ?? undefined),
    isPending: ref(false),
    isError: computed(() => currentError.value !== null),
    error: currentError,
    refetch: vi.fn<() => void>(),
  } as unknown as ReturnType<typeof useEtfDetail>)
  return mount(EtfDetailPage, {
    global: {
      stubs: {
        RouterLink: RouterLinkStub,
        AppLayout: { template: '<slot />' },
        BaseErrorState: { template: '<div data-testid="error-state">오류</div>', emits: ['retry'] },
        BaseSkeleton: { template: '<div />' },
        teleport: true,
      },
    },
  })
}

describe('EtfDetailPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('이름·종목코드·종가와 가격 기준일·등락률·기간 수익률·운용사·기초지수·순자산·분류 태그를 보여준다 (MVP-D02)', () => {
    const text = mountWith(baseEtf).text()
    for (const expected of [
      '테스트ETF',
      '000000',
      '10,000원',
      '2026.12.10 종가',
      '+1.23%',
      '테스트운용',
      '테스트지수',
      '주식',
      '미국',
      '환헤지',
      '반도체',
      '서비스 분류',
    ]) {
      expect(text).toContain(expected)
    }
    expect(mountWith(baseEtf).find('[data-cell="netAssets"]').text()).not.toContain('-')
  })

  it('종목코드는 이름 옆에, 종가·등락률·기준일은 상단 한 줄에 둔다 (목업 상세)', () => {
    const wrapper = mountWith(baseEtf)
    const title = wrapper.find('[data-testid="title"]')
    expect(title.text()).toContain('테스트ETF')
    expect(title.text()).toContain('000000')
    const header = wrapper.find('header')
    expect(header.find('[data-area="price"]').exists()).toBe(true)
    expect(header.find('[data-tag="assetClass"]').text()).toContain('자산 유형')
    expect(header.find('[data-tag="theme"]').text()).toContain('서비스 분류')
  })

  it('수익률은 가격 움직임 영역에, 운용사·기초지수·순자산·상장일은 아래 기본 정보 영역에 둔다 (목업 상세)', () => {
    const wrapper = mountWith(baseEtf)
    expect(wrapper.find('[data-area="returns"] h2').text()).toBe('가격은 얼마나 움직였을까요?')
    const info = wrapper.find('[data-area="info"]')
    expect(info.find('h2').text()).toBe('기본 정보')
    expect(info.findAll('[data-cell]').map((c) => c.attributes('data-cell'))).toEqual([
      'issuer',
      'indexName',
      'netAssets',
      'listedDate',
    ])
    expect(info.find('[data-cell="listedDate"] dd').text()).toBe('2020.01.02')
    const html = wrapper.html()
    expect(html.indexOf('data-area="returns"')).toBeLessThan(html.indexOf('data-area="info"'))
  })

  it('기간 수익률 4개를 분배금 재투자 기준으로 보여주고 1년을 강조한다 (MVP-D02)', () => {
    const wrapper = mountWith(baseEtf)
    const returns = wrapper.find('[data-area="returns"]')
    expect(returns.text()).toContain('분배금 재투자 기준')
    expect(wrapper.findAll('[data-period]').map((p) => p.attributes('data-period'))).toEqual([
      'oneMonth',
      'threeMonth',
      'oneYear',
      'twoYear',
    ])
    expect(wrapper.find('[data-period="oneYear"]').classes()).toContain('bg-brand-soft')
  })

  it('종가 미갱신이면 M월 D일 종가와 종가 미갱신 배지를 붙이고 등락률을 비운다 (MVP-D02)', () => {
    const wrapper = mountWith({
      ...baseEtf,
      price: { ...baseEtf.price, stale: true, changeRate: null, baseDate: '2026-12-07' },
    })
    const price = wrapper.find('[data-area="price"]')
    expect(price.text()).toContain('12월 7일 종가')
    expect(price.text()).toContain('종가 미갱신')
    expect(price.text()).not.toContain('%')
  })

  it('없는 종목코드면 찾을 수 없는 ETF예요를 안내하고 목록으로 이동한다 (MVP-D01)', async () => {
    mountWith(null, { error: new ApiError(404, 'ETF_NOT_FOUND', []) })
    await flushPromises()
    expect(mockToast.show).toHaveBeenCalledWith('찾을 수 없는 ETF예요')
    expect(mockRouter.replace).toHaveBeenCalledWith('/etfs')
  })

  it('상장폐지 ETF는 상장폐지(폐지일)와 마지막 종가만 보여주고 수익률·순자산·등락률을 숨긴다 (MVP-D01)', () => {
    const wrapper = mountWith({
      ...baseEtf,
      listingStatus: 'DELISTED',
      delistedOn: '2026-12-01',
      price: { ...baseEtf.price, changeRate: null, netAssets: null, baseDate: '2026-11-27' },
      returns: delistedReturns,
    })
    expect(wrapper.find('[data-testid="delisted"]').text()).toBe('상장폐지(2026.12.01)')
    expect(wrapper.text()).toContain('기본 정보만 보여드려요')
    expect(wrapper.find('[data-cell="listedDate"]').exists()).toBe(true)
    expect(wrapper.text()).toContain('10,000원')
    expect(wrapper.text()).toContain('2026.11.27 종가')
    expect(wrapper.find('[data-area="returns"]').exists()).toBe(false)
    expect(wrapper.find('[data-cell="netAssets"]').exists()).toBe(false)
    expect(wrapper.find('[data-area="price"]').text()).not.toContain('%')
  })

  it('상장폐지일을 모르면 상장폐지만 보여준다 (MVP-D01)', () => {
    const wrapper = mountWith({ ...baseEtf, listingStatus: 'DELISTED', returns: delistedReturns })
    expect(wrapper.find('[data-testid="delisted"]').text()).toBe('상장폐지')
  })

  it('서버 오류로 응답을 받지 못하면 화면 전체 오류를 보여준다 (MVP-D01)', () => {
    const wrapper = mountWith(null, { error: new ApiError(500, 'INTERNAL_ERROR', []) })
    expect(wrapper.find('[data-testid="error-state"]').exists()).toBe(true)
    expect(mockRouter.replace).not.toHaveBeenCalled()
  })

  it('남은 데이터가 있어도 다시 조회가 실패하면 화면 전체 오류를 보여준다 (MVP-D01)', () => {
    const wrapper = mountWith(baseEtf, { error: new ApiError(500, 'INTERNAL_ERROR', []) })
    expect(wrapper.find('[data-testid="error-state"]').exists()).toBe(true)
    expect(wrapper.text()).not.toContain('테스트ETF')
  })

  it('일부 값만 없으면 그 자리만 -와 데이터 미확인 툴팁, 사유가 있으면 사유 문구를 보여준다 (MVP-D01)', () => {
    const wrapper = mountWith({
      ...baseEtf,
      issuer: null,
      indexName: null,
      missingReasons: { indexName: 'UNDISCLOSED' },
    })
    expect(wrapper.find('[data-cell="issuer"]').text()).toContain('-')
    expect(wrapper.find('[data-cell="issuer"]').text()).toContain('데이터 미확인')
    expect(wrapper.find('[data-cell="indexName"] dd').text()).toBe('미공개')
    expect(wrapper.text()).toContain('테스트ETF')
  })

  it('ETFro 기준일이 없으면 수익률 영역에 기준일 문구를 붙이지 않는다 (MVP-D07)', () => {
    const wrapper = mountWith({ ...baseEtf, returns: { ...baseEtf.returns, baseDate: null } })
    expect(wrapper.find('[data-area="returns"]').text()).not.toContain('기준일')
    expect(wrapper.find('[data-area="returns"]').text()).not.toContain('- 기준')
  })

  it('영역별로 지연이면 지연 배지를 붙인다 (MVP-D07)', () => {
    const delayed = mountWith({
      ...baseEtf,
      price: { ...baseEtf.price, delayed: true },
      returns: { ...baseEtf.returns, delayed: true },
    })
    expect(delayed.find('[data-testid="price-delayed"]').exists()).toBe(true)
    expect(delayed.find('[data-testid="returns-delayed"]').exists()).toBe(true)

    const onTime = mountWith(baseEtf)
    expect(onTime.find('[data-testid="price-delayed"]').exists()).toBe(false)
    expect(onTime.find('[data-testid="returns-delayed"]').exists()).toBe(false)
  })

  it('출처는 상단에 한 번, 최종 판단은 직접 해주세요는 하단에 한 번만 보인다 (MVP-D07)', () => {
    const wrapper = mountWith(baseEtf)
    const text = wrapper.text()
    expect(text.split('출처: 한국거래소 통계정보, 제로인(ETFro)').length - 1).toBe(1)
    expect(text.split('최종 판단은 직접 해주세요').length - 1).toBe(1)
    expect(text.indexOf('출처:')).toBeLessThan(text.indexOf('테스트ETF'))
    expect(text.lastIndexOf('최종 판단은 직접 해주세요')).toBeGreaterThan(
      text.indexOf('기간 수익률'),
    )
  })

  it('구성종목 영역을 종목 행과 구성 기준일과 함께 보여준다 (MVP-D03)', () => {
    const holdings = mountWith(baseEtf).find('[data-area="holdings"]')
    expect(holdings.exists()).toBe(true)
    expect(holdings.text()).toContain('테스트종목A')
    expect(holdings.text()).toContain('공개된 구성종목 2개')
    expect(holdings.find('[data-testid="holdings-base-date"]').text()).toBe('2026.12.04 기준')
  })

  it('구버전 상세 응답에 구성종목이 없으면 기존 상세 정보는 계속 보여준다', () => {
    const legacyEtf: Partial<EtfDetail> = { ...baseEtf }
    delete legacyEtf.holdings

    const wrapper = mountWith(legacyEtf as EtfDetail)

    expect(wrapper.find('[data-area="holdings"]').exists()).toBe(false)
    expect(wrapper.find('[data-area="info"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="error-state"]').exists()).toBe(false)
  })

  it('캐시된 다른 ETF로 바로 전환하면 구성종목을 다시 10행만 보여준다', async () => {
    const holdings = {
      ...baseEtf.holdings,
      items: Array.from({ length: 12 }, (_, index) => ({
        rank: index + 1,
        name: `구성종목 ${index + 1}`,
        weight: 0.05,
        cashOrDerivative: false,
      })),
    }
    const etf = ref({ ...baseEtf, holdings })
    const wrapper = mountWith(etf)

    await wrapper.get('[data-area="holdings"] button').trigger('click')
    expect(wrapper.findAll('[data-holding]')).toHaveLength(12)

    etf.value = { ...baseEtf, ticker: '000001', holdings }
    await flushPromises()

    expect(wrapper.findAll('[data-holding]')).toHaveLength(10)
    expect(wrapper.get('[data-area="holdings"] button').text()).toBe('전체 보기')
  })

  it('상장폐지 ETF는 구성종목 값이 와도 구성종목 영역을 보여주지 않는다 (MVP-D01)', () => {
    // 응답에 구성종목이 남아 있어도 화면이 숨기는지 본다
    const wrapper = mountWith({
      ...baseEtf,
      listingStatus: 'DELISTED',
      delistedOn: '2026-12-01',
      returns: delistedReturns,
    })
    expect(wrapper.find('[data-area="holdings"]').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('구성종목')
  })

  it('다른 영역 값이 비어 있어도 구성종목 영역은 그대로 보인다 (MVP-D01)', () => {
    const wrapper = mountWith({
      ...baseEtf,
      issuer: null,
      indexName: null,
      price: {
        ...baseEtf.price,
        closePrice: null,
        changeRate: null,
        netAssets: null,
        baseDate: null,
      },
      returns: {
        ...baseEtf.returns,
        oneMonth: null,
        threeMonth: null,
        oneYear: null,
        twoYear: null,
        baseDate: null,
      },
    })
    const holdings = wrapper.find('[data-area="holdings"]')
    expect(holdings.text()).toContain('테스트종목A')
    expect(holdings.text()).toContain('2026.12.04 기준')
  })

  it('구성종목이 하나도 없으면 그 영역만 미확인이고 다른 영역은 그대로다 (MVP-D03)', () => {
    const wrapper = mountWith({
      ...baseEtf,
      holdings: { ...baseEtf.holdings, items: [], baseDate: null },
    })
    expect(wrapper.find('[data-area="holdings"]').text()).toContain('데이터 미확인')
    expect(wrapper.find('[data-area="holdings"] table').exists()).toBe(false)
    expect(wrapper.find('[data-area="returns"]').exists()).toBe(true)
  })

  it('화면 텍스트 어디에도 전체 종목이라는 말이 없다 (MVP-D03)', () => {
    expect(mountWith(baseEtf).text()).not.toContain('전체 종목')
  })
})
