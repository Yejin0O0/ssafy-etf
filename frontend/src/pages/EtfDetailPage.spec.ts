import { beforeEach, describe, expect, it, vi } from 'vitest'
import { computed, ref, toValue, type Ref } from 'vue'
import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'

import { ApiError } from '@/shared/api'
import type { EtfCompareCandidates, EtfDetail } from '@/features/etf'
import EtfDetailPage from './EtfDetailPage.vue'

const { mockRouter, mockToast } = vi.hoisted(() => ({
  mockRouter: { push: vi.fn<() => void>(), replace: vi.fn<() => void>() },
  mockToast: { show: vi.fn<(msg: string) => number>() },
}))

vi.mock('@/features/etf', async () => {
  const actual = await vi.importActual<typeof import('@/features/etf')>('@/features/etf')
  return {
    ...actual,
    useEtfDetail: vi.fn<typeof actual.useEtfDetail>(),
    useEtfCompareCandidates: vi.fn<typeof actual.useEtfCompareCandidates>(),
  }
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

import { EtfCompareCandidatesSection, useEtfCompareCandidates, useEtfDetail } from '@/features/etf'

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
  fees: {
    totalFee: 0.0045,
    ter: 0.0052,
    tradingCost: 0.0011,
    baseDate: '2026-11-30',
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
    partiallyDisclosed: false,
  },
  distributions: {
    frequency: 'MONTHLY',
    rate: 0.0345,
    payments: [{ recordDate: '2026-11-27', payDate: '2026-12-01', amountPerShare: 1200 }],
    baseDate: '2026-12-10',
    source: 'ETFRO',
    delayed: false,
  },
  risk: {
    riskLevel: 4,
    method: 'STANDARD',
    weeksUsed: 156,
    calcPeriodStart: '2023-12-08',
    calcPeriodEnd: '2026-12-04',
    calcBaseDate: '2026-12-10',
    yieldMultiple: 1,
  },
  missingReasons: {},
}

// 상장폐지는 비용 값과 기준일이 모두 비어 온다
const delistedFees: EtfDetail['fees'] = {
  totalFee: null,
  ter: null,
  tradingCost: null,
  baseDate: null,
  source: 'ETFRO',
  delayed: false,
}

const noRisk: EtfDetail['risk'] = {
  riskLevel: null,
  method: null,
  weeksUsed: null,
  calcPeriodStart: null,
  calcPeriodEnd: null,
  calcBaseDate: null,
  yieldMultiple: null,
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

const candidates: EtfCompareCandidates = {
  sameIndex: [
    {
      ticker: '111111',
      name: '테스트ETF 같은지수',
      indexName: '테스트지수 200',
      totalFee: 0.0005,
      netAssets: 100_000_000_000,
      yieldMultiple: 1,
    },
  ],
  holdingOverlap: [
    {
      ticker: '222222',
      name: '테스트ETF 겹침',
      overlapCount: 4,
      overlapNames: ['테스트종목A', '테스트종목B'],
      totalFee: 0.0009,
      netAssets: 50_000_000_000,
    },
  ],
}

function mountWith(
  etf:
    | (Omit<EtfDetail, 'risk' | 'fees'> & Partial<Pick<EtfDetail, 'risk' | 'fees'>>)
    | Ref<EtfDetail>
    | null,
  {
    error = null as Error | null,
    candidatesError = false,
  }: { error?: Error | null; candidatesError?: boolean } = {},
) {
  const currentError = ref(error)
  vi.mocked(useEtfCompareCandidates).mockReturnValue({
    data: ref(candidatesError ? undefined : candidates),
    isError: ref(candidatesError),
  } as unknown as ReturnType<typeof useEtfCompareCandidates>)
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
        // 평가 영역은 로그인·조회 상태가 필요해 EtfRatingSection.spec이 따로 본다. 여기서는 붙는 자리와 받는 값만 본다
        EtfRatingSection: {
          props: ['ticker', 'isDelisted'],
          template:
            '<section data-testid="rating-section" :data-ticker="ticker" :data-delisted="String(isDelisted)" />',
        },
        // 하트는 로그인·조회 상태가 필요해 EtfInterestHeart.spec이 따로 본다. 여기서는 붙는 자리와 받는 값만 본다
        EtfInterestHeart: {
          props: ['ticker'],
          template: '<button data-testid="interest-heart" :data-ticker="ticker" />',
        },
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

  it('관심 ETF 하트는 이름 줄에 붙고 상장폐지 ETF에도 보인다 (MVP-W01)', () => {
    const heart = mountWith(baseEtf).get('[data-testid="title"] [data-testid="interest-heart"]')
    expect(heart.attributes('data-ticker')).toBe('000000')

    const delisted = mountWith({
      ...baseEtf,
      listingStatus: 'DELISTED',
      delistedOn: '2026-11-30',
      returns: delistedReturns,
    })
    expect(delisted.find('[data-testid="interest-heart"]').exists()).toBe(true)
  })

  it('평가 영역은 기본 정보 앞에 붙고 종목코드와 상장폐지 여부를 넘겨 받는다 (MVP-D08·D09)', () => {
    const wrapper = mountWith(baseEtf)
    const rating = wrapper.get('[data-testid="rating-section"]')
    expect(rating.attributes('data-ticker')).toBe('000000')
    expect(rating.attributes('data-delisted')).toBe('false')
    const html = wrapper.html()
    expect(html.indexOf('data-testid="rating-section"')).toBeLessThan(
      html.indexOf('data-area="info"'),
    )

    const delisted = mountWith({
      ...baseEtf,
      listingStatus: 'DELISTED',
      delistedOn: '2026-11-30',
      returns: delistedReturns,
    })
    expect(delisted.get('[data-testid="rating-section"]').attributes('data-delisted')).toBe('true')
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

  describe('위험 영역 (MVP-D05)', () => {
    const risk = (wrapper: ReturnType<typeof mountWith>) => wrapper.find('[data-area="risk"]')

    it('가격 움직임 영역 안에 전체 형 게이지와 산출 방식 설명을 보여주고 단계 숫자는 없다', () => {
      const wrapper = mountWith(baseEtf)
      const area = wrapper.find('[data-area="returns"] [data-area="risk"]')
      expect(area.exists()).toBe(true)
      expect(area.findAll('[data-cell]')).toHaveLength(6)
      expect(area.findAll('[data-cell="on"]')).toHaveLength(3)
      expect(area.text()).toContain('가격 변동 보통 · 서비스 산출 기준')
      expect(area.text()).toContain('최근 3년 동안 가격이 오르내린 폭을 바탕으로 계산했어요.')
      expect(area.text()).not.toContain('대체 기준')
      expect(area.text()).not.toMatch(/\d\s*단계/)
    })

    it.each([
      ['SHORT_HISTORY', 100, '확보된 기간의 가격 변동을 바탕으로 계산했어요.'],
      ['ASSET_CLASS', 30, '가격 이력이 짧아 ETF의 자산 유형 등을 바탕으로 표시했어요.'],
    ] as const)(
      '산출 방식이 %s면 해당 설명과 대체 기준을 보여준다',
      (method, weeksUsed, sentence) => {
        const wrapper = mountWith({ ...baseEtf, risk: { ...baseEtf.risk, method, weeksUsed } })
        expect(risk(wrapper).text()).toContain(sentence)
        expect(risk(wrapper).text()).not.toContain('최근 3년 동안')
        expect(risk(wrapper).text()).toContain('대체 기준')
      },
    )

    it('대체 기준(SHORT_HISTORY) ETF는 게이지 설명에 계산 기간 날짜가 함께 보이고, STANDARD는 기간이 없다', () => {
      const shortHistory = mountWith({
        ...baseEtf,
        risk: {
          ...baseEtf.risk,
          method: 'SHORT_HISTORY',
          weeksUsed: 100,
          calcPeriodStart: '2025-01-03',
        },
      })
      expect(risk(shortHistory).text()).toContain(
        '확보된 기간의 가격 변동을 바탕으로 계산했어요. (2025.01.03 ~ 2026.12.04)',
      )
      expect(risk(mountWith(baseEtf)).text()).not.toContain('2023.12.08')
    })

    it('위험 수준이 비면 대체 기준이어도 설명과 계산 기간이 없다', () => {
      const wrapper = mountWith({
        ...baseEtf,
        risk: {
          ...noRisk,
          method: 'SHORT_HISTORY',
          calcPeriodStart: '2025-01-03',
          calcPeriodEnd: '2026-12-04',
        },
      })
      expect(risk(wrapper).text()).not.toContain('바탕으로')
      expect(risk(wrapper).text()).not.toContain('2025.01.03')
    })

    it.each([
      [2, '지수 하루 수익률의 2배를 따라가요'],
      [-1, '지수 하루 수익률을 반대로 따라가요'],
    ])('추종 배수가 %s이면 배수 안내 배지를 보여준다', (yieldMultiple, text) => {
      const wrapper = mountWith({ ...baseEtf, risk: { ...baseEtf.risk, yieldMultiple } })
      expect(risk(wrapper).text()).toContain(text)
    })

    it('추종 배수가 1이거나 없으면 배수 안내가 없다', () => {
      for (const yieldMultiple of [1, null]) {
        const wrapper = mountWith({ ...baseEtf, risk: { ...baseEtf.risk, yieldMultiple } })
        expect(risk(wrapper).text()).not.toContain('따라가요')
      }
    })

    it('위험 수준이 확인 중이면 게이지 대신 가격 변동 정보 확인 중만 보여주고 설명은 없다', () => {
      const wrapper = mountWith({
        ...baseEtf,
        risk: { ...baseEtf.risk, riskLevel: null },
        missingReasons: { riskLevel: 'CHECKING' },
      })
      expect(risk(wrapper).text()).toContain('가격 변동 정보 확인 중')
      expect(risk(wrapper).find('[data-cell]').exists()).toBe(false)
      expect(risk(wrapper).text()).not.toContain('바탕으로')
      expect(risk(wrapper).text()).not.toContain('대체 기준')
    })

    it('이전 API 응답에 위험 블록이 없어도 ETF 이름과 수익률을 보여준다', () => {
      const { risk: _risk, ...legacyEtf } = baseEtf
      const wrapper = mountWith(legacyEtf)

      expect(wrapper.text()).toContain('테스트ETF')
      expect(wrapper.find('[data-area="returns"]').exists()).toBe(true)
      expect(risk(wrapper).text()).toContain('데이터 미확인')
    })

    it('사유 없이 위험 수준이 비면 -와 데이터 미확인 툴팁만 보여주고 설명은 없다', () => {
      const wrapper = mountWith({ ...baseEtf, risk: noRisk })
      expect(risk(wrapper).text()).toContain('-')
      expect(risk(wrapper).text()).toContain('데이터 미확인')
      expect(risk(wrapper).find('[data-cell]').exists()).toBe(false)
      expect(risk(wrapper).text()).not.toContain('바탕으로')
      expect(risk(wrapper).text()).not.toContain('대체 기준')
    })

    it('상장폐지 ETF에는 위험 영역이 없다', () => {
      const wrapper = mountWith({
        ...baseEtf,
        listingStatus: 'DELISTED',
        returns: delistedReturns,
        risk: noRisk,
      })
      expect(wrapper.find('[data-area="risk"]').exists()).toBe(false)
      expect(wrapper.text()).not.toContain('가격 변동')
    })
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
      fees: delistedFees,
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

  it('분배금 영역을 가격 움직임 영역 아래 기본 정보 영역 위에 둔다 (MVP-D06)', () => {
    const wrapper = mountWith(baseEtf)
    const area = wrapper.find('[data-area="distributions"]')
    expect(area.exists()).toBe(true)
    expect(area.text()).toContain('2026.11.27')
    const html = wrapper.html()
    expect(html.indexOf('data-area="returns"')).toBeLessThan(
      html.indexOf('data-area="distributions"'),
    )
    expect(html.indexOf('data-area="distributions"')).toBeLessThan(html.indexOf('data-area="info"'))
  })

  it('구버전 상세 응답에 분배금이 없으면 기존 상세 정보는 계속 보여준다', () => {
    const legacyEtf: Partial<EtfDetail> = { ...baseEtf }
    delete legacyEtf.distributions

    const wrapper = mountWith(legacyEtf as EtfDetail)

    expect(wrapper.find('[data-area="distributions"]').exists()).toBe(false)
    expect(wrapper.find('[data-area="info"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="error-state"]').exists()).toBe(false)
  })

  it('상장폐지 ETF는 분배금 값이 와도 분배금 영역을 보여주지 않는다 (MVP-D01)', () => {
    // 응답에 지급 내역이 남아 있어도 화면이 숨기는지 본다
    const wrapper = mountWith({ ...baseEtf, listingStatus: 'DELISTED', returns: delistedReturns })
    expect(wrapper.find('[data-area="distributions"]').exists()).toBe(false)
  })

  it('다른 영역이 결측이어도 분배금 영역은 보인다 (MVP-D01)', () => {
    const wrapper = mountWith({
      ...baseEtf,
      issuer: null,
      indexName: null,
      price: { ...baseEtf.price, closePrice: null, baseDate: null },
      returns: { ...baseEtf.returns, oneYear: null, baseDate: null },
    })
    const area = wrapper.find('[data-area="distributions"]')
    expect(area.exists()).toBe(true)
    expect(area.text()).toContain('2026.11.27')
  })

  it('상장폐지일을 모르면 상장폐지만 보여준다 (MVP-D01)', () => {
    const wrapper = mountWith({
      ...baseEtf,
      listingStatus: 'DELISTED',
      returns: delistedReturns,
      fees: delistedFees,
    })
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

  describe('비교 후보 ETF 영역 (CMP-03)', () => {
    it('상장 ETF면 이 ETF 코드로 비교 후보를 조회해 구성종목 영역 아래 분배금 영역 위에 보여준다', () => {
      const wrapper = mountWith(baseEtf)
      const area = wrapper.find('[data-area="compare-candidates"]')
      expect(area.exists()).toBe(true)
      expect(area.text()).toContain('이 ETF와 비교해 볼 만한 ETF')
      expect(area.text()).toContain('같은 테스트지수 200을 따라요 · 총보수 0.05%')
      expect(area.text()).toContain('상위 10개 중 4개가 같아요 · 테스트종목A, 테스트종목B 외')
      const [ticker, enabled] = vi.mocked(useEtfCompareCandidates).mock.calls[0]!
      expect(toValue(ticker)).toBe('000000')
      expect(toValue(enabled)).toBe(true)
      const html = wrapper.html()
      expect(html.indexOf('data-area="holdings"')).toBeLessThan(
        html.indexOf('data-area="compare-candidates"'),
      )
      expect(html.indexOf('data-area="compare-candidates"')).toBeLessThan(
        html.indexOf('data-area="distributions"'),
      )
    })

    it('[비교하기]는 이 ETF를 첫 번째로 둔 비교 화면으로 간다', () => {
      const links = mountWith(baseEtf)
        .findComponent(EtfCompareCandidatesSection)
        .findAllComponents(RouterLinkStub)
        .map((link) => link.props('to'))
      expect(links).toContain('/compare?codes=000000,111111')
      expect(links).toContain('/compare?codes=000000,222222')
    })

    it('비교 후보 조회가 실패하면 영역만 없고 다른 영역은 그대로다', () => {
      const wrapper = mountWith(baseEtf, { candidatesError: true })
      expect(wrapper.find('[data-area="compare-candidates"]').exists()).toBe(false)
      expect(wrapper.find('[data-testid="error-state"]').exists()).toBe(false)
      expect(wrapper.find('[data-area="holdings"]').exists()).toBe(true)
      expect(wrapper.find('[data-area="info"]').exists()).toBe(true)
    })

    it('상장폐지 ETF는 영역이 없고 비교 후보를 조회하지 않는다 (CMP-03)', () => {
      const wrapper = mountWith({
        ...baseEtf,
        listingStatus: 'DELISTED',
        delistedOn: '2026-06-30',
      })
      expect(wrapper.find('[data-area="compare-candidates"]').exists()).toBe(false)
      const [, enabled] = vi.mocked(useEtfCompareCandidates).mock.calls[0]!
      expect(toValue(enabled)).toBe(false)
    })

    it('상세 응답을 받기 전에는 비교 후보를 조회하지 않는다', () => {
      mountWith(null)
      const [, enabled] = vi.mocked(useEtfCompareCandidates).mock.calls[0]!
      expect(toValue(enabled)).toBe(false)
    })

    it('상세 화면 어디에도 비교에 담기 버튼이 없다 (CMP-01)', () => {
      expect(mountWith(baseEtf).text()).not.toContain('비교에 담기')
    })
  })

  describe('비용 영역 (MVP-D04)', () => {
    it('이전 API 응답에 비용 객체가 없으면 비용 영역만 숨긴다', () => {
      const { fees: _fees, ...legacyEtf } = baseEtf
      const wrapper = mountWith(legacyEtf)
      expect(wrapper.find('[data-area="fees"]').exists()).toBe(false)
      expect(wrapper.find('[data-area="returns"]').exists()).toBe(true)
      expect(wrapper.find('[data-area="info"]').text()).toContain('기본 정보')
    })

    it('총보수는 처음부터 보이고, 자세히 보기를 누르면 합성총보수·거래비용이 보이고 다시 누르면 접힌다', async () => {
      const wrapper = mountWith(baseEtf)
      const fees = () => wrapper.find('[data-area="fees"]')
      const toggle = fees().find('[data-testid="fees-toggle"]')
      expect(fees().find('[data-fee="totalFee"]').text()).toContain('0.45%')
      expect(fees().find('[data-fee="ter"]').exists()).toBe(false)
      expect(fees().find('[data-fee="tradingCost"]').exists()).toBe(false)
      expect(toggle.attributes('aria-expanded')).toBe('false')

      await toggle.trigger('click')
      expect(fees().find('[data-fee="ter"]').text()).toContain('0.52%')
      expect(fees().find('[data-fee="tradingCost"]').text()).toContain('0.11%')
      expect(toggle.attributes('aria-expanded')).toBe('true')

      await toggle.trigger('click')
      expect(fees().find('[data-fee="ter"]').exists()).toBe(false)
      expect(toggle.attributes('aria-expanded')).toBe('false')
    })

    it('펼치면 세 항목마다 ⓘ 설명이 있다', async () => {
      const wrapper = mountWith(baseEtf)
      await wrapper.find('[data-testid="fees-toggle"]').trigger('click')
      for (const key of ['totalFee', 'ter', 'tradingCost']) {
        expect(wrapper.find(`[data-fee="${key}"] button[aria-label$="설명"]`).exists()).toBe(true)
      }
    })

    it('펼친 상태에서도 세 비용을 더한 값과 합계 문구가 없다', async () => {
      const wrapper = mountWith(baseEtf)
      await wrapper.find('[data-testid="fees-toggle"]').trigger('click')
      const text = wrapper.find('[data-area="fees"]').text()
      // 0.45% + 0.52% + 0.11% = 1.08%
      expect(text).not.toContain('1.08%')
      expect(text).not.toContain('합계')
      expect(text).not.toContain('합산')
    })

    it('값이 없으면 사유가 없을 때 -와 데이터 미확인, 사유가 있으면 그 문구를 보인다', async () => {
      const wrapper = mountWith({
        ...baseEtf,
        fees: { ...baseEtf.fees, totalFee: null, tradingCost: null },
        missingReasons: { 'fees.tradingCost': 'NOT_APPLICABLE' },
      })
      const totalFee = wrapper.find('[data-fee="totalFee"]')
      expect(totalFee.find('dd').text()).toContain('-')
      expect(totalFee.text()).toContain('데이터 미확인')
      await wrapper.find('[data-testid="fees-toggle"]').trigger('click')
      expect(wrapper.find('[data-fee="tradingCost"] dd').text()).toBe('해당 없음')
    })

    it('제목 옆에 보수 기준일을 보이고, 지연이면 지연 배지를 붙인다 (MVP-D07)', () => {
      const onTime = mountWith(baseEtf)
      expect(onTime.find('[data-area="fees"]').text()).toContain('2026.11.30 기준')
      expect(onTime.find('[data-testid="fees-delayed"]').exists()).toBe(false)

      const delayed = mountWith({ ...baseEtf, fees: { ...baseEtf.fees, delayed: true } })
      expect(delayed.find('[data-testid="fees-delayed"]').text()).toBe('지연')
    })

    it('보수 기준일이 없으면 기준일 문구를 붙이지 않고, 영역 안에 출처를 반복하지 않는다 (MVP-D07)', () => {
      const wrapper = mountWith({ ...baseEtf, fees: { ...baseEtf.fees, baseDate: null } })
      const text = wrapper.find('[data-area="fees"]').text()
      expect(text).not.toContain('기준')
      expect(text).not.toContain('출처')
    })

    it('가격 움직임 영역과 기본 정보 영역 사이에 둔다', () => {
      const html = mountWith(baseEtf).html()
      expect(html.indexOf('data-area="returns"')).toBeLessThan(html.indexOf('data-area="fees"'))
      expect(html.indexOf('data-area="fees"')).toBeLessThan(html.indexOf('data-area="info"'))
    })

    it('상장폐지 ETF에는 비용 영역이 없다 (MVP-D01)', () => {
      const wrapper = mountWith({
        ...baseEtf,
        listingStatus: 'DELISTED',
        returns: delistedReturns,
        fees: delistedFees,
      })
      expect(wrapper.find('[data-area="fees"]').exists()).toBe(false)
    })
  })
})
