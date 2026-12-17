import type { EtfDetail } from '@/features/etf'

/**
 * 비교 화면 테스트·스토리용 예시 ETF 상세. 실제 데이터처럼 보이지 않게 이름을 '테스트'로 쓴다.
 * code만 바꿔 여러 열을 만든다.
 */
export function compareFixture(ticker: string, overrides: Partial<EtfDetail> = {}): EtfDetail {
  return {
    ticker,
    name: `테스트ETF ${ticker}`,
    issuer: '테스트운용',
    indexName: '테스트지수',
    assetClass: 'STOCK',
    region: 'US',
    themes: [],
    currencyHedged: false,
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
        { rank: 2, name: '테스트종목B', weight: 0.15, cashOrDerivative: false },
        { rank: 3, name: '테스트종목C', weight: 0.1, cashOrDerivative: false },
        { rank: 4, name: '테스트종목D', weight: 0.08, cashOrDerivative: false },
        { rank: 5, name: '테스트종목E', weight: 0.05, cashOrDerivative: false },
        { rank: 6, name: '테스트종목F', weight: 0.04, cashOrDerivative: false },
      ],
      baseDate: '2026-12-04',
      source: 'ETFRO',
      delayed: false,
      partiallyDisclosed: false,
    },
    distributions: {
      frequency: 'QUARTERLY',
      rate: 0.0123,
      payments: [],
      baseDate: '2026-12-10',
      source: 'ETFRO',
      delayed: false,
    },
    risk: {
      riskLevel: 3,
      method: 'STANDARD',
      weeksUsed: 156,
      calcPeriodStart: '2023-12-08',
      calcPeriodEnd: '2026-12-04',
      calcBaseDate: '2026-12-10',
      yieldMultiple: 1,
    },
    missingReasons: {},
    ...overrides,
  }
}

/** 상장폐지 ETF. 시세·수익률·보수·구성·분배·위험은 비어 오고 마지막 종가와 날짜만 있다 (MVP-D01) */
export function delistedCompareFixture(ticker: string): EtfDetail {
  const base = compareFixture(ticker)
  return {
    ...base,
    name: `테스트ETF ${ticker} 폐지`,
    listingStatus: 'DELISTED',
    delistedOn: '2026-06-30',
    price: { ...base.price, changeRate: null, netAssets: null, baseDate: '2026-06-29' },
    returns: {
      ...base.returns,
      oneMonth: null,
      threeMonth: null,
      oneYear: null,
      twoYear: null,
      baseDate: null,
    },
    fees: { ...base.fees, totalFee: null, ter: null, tradingCost: null, baseDate: null },
    holdings: { ...base.holdings, items: [], baseDate: null },
    distributions: { ...base.distributions, frequency: null, rate: null, baseDate: null },
    risk: { ...base.risk, riskLevel: null, method: null },
  }
}

/** 결측이 많은 ETF. 미확인·미공개·해당 없음이 섞여 있다 (ADR 0027) */
export function sparseCompareFixture(ticker: string): EtfDetail {
  const base = compareFixture(ticker)
  return {
    ...base,
    issuer: null,
    indexName: null,
    assetClass: null,
    price: { ...base.price, netAssets: null },
    returns: { ...base.returns, oneYear: null, threeMonth: null },
    fees: { ...base.fees, totalFee: null },
    holdings: { ...base.holdings, items: [], partiallyDisclosed: false },
    distributions: { ...base.distributions, frequency: 'NONE', rate: null },
    risk: { ...base.risk, riskLevel: null, method: null },
    missingReasons: {
      'fees.totalFee': 'UNDISCLOSED',
      'returns.oneYear': 'NOT_APPLICABLE',
      riskLevel: 'CHECKING',
    },
  }
}
