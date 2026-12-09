import type { HomeEtfIndexItem, HomeEtfIndexResponse } from './types'

// 테스트·스토리용 오늘의 INDEX 세트. 상품명은 실제 ETF, 그 밖의 값은 시연용이다
const item = (
  homeIndex: HomeEtfIndexItem['homeIndex'],
  ticker: string | null,
  name: string | null,
  assetClass: string | null = 'STOCK',
  region: string | null = 'DOMESTIC',
): HomeEtfIndexItem => ({ homeIndex, ticker, name, assetClass, region, missingReasons: {} })

export const homeEtfIndexFixture: HomeEtfIndexResponse = {
  baseDate: '2026-12-09',
  items: [
    item('US_MARKET', '360750', 'TIGER 미국S&P500', 'STOCK', 'US'),
    item('SEMICONDUCTOR', '091160', 'KODEX 반도체'),
    item('COVERED_CALL', null, null, null, null),
    item('DOMESTIC_BOND', '114260', 'KODEX 국고채3년', 'BOND', 'DOMESTIC'),
    item('REITS', '329200', 'TIGER 리츠부동산인프라', 'REAL_ESTATE', 'DOMESTIC'),
    item('DOMESTIC_MARKET', '069500', 'KODEX 200'),
  ],
}
