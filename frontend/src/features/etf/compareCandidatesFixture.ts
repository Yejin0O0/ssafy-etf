import type { EtfCompareCandidates } from './types'

/**
 * 비교 후보 ETF 테스트·스토리용 예시 응답 (CMP-03). 실제 데이터처럼 보이지 않게 이름을 '테스트'로 쓴다.
 * BE가 정한 순서(같은 지수는 순자산총액 큰 순, 겹침은 겹친 개수 많은 순)로 3개씩 둔다.
 */
export const compareCandidatesFixture: EtfCompareCandidates = {
  sameIndex: [
    {
      ticker: '100001',
      name: '테스트ETF 대표지수 A',
      indexName: '테스트지수 200',
      totalFee: 0.0005,
      netAssets: 7_200_000_000_000,
      yieldMultiple: 1,
    },
    {
      ticker: '100002',
      name: '테스트ETF 대표지수 B',
      indexName: '테스트지수 200',
      totalFee: 0.0015,
      netAssets: 1_100_000_000_000,
      yieldMultiple: 1,
    },
    {
      ticker: '100003',
      name: '테스트ETF 대표지수 C',
      indexName: '테스트지수 200',
      totalFee: null,
      netAssets: 90_000_000_000,
      yieldMultiple: 1,
    },
  ],
  holdingOverlap: [
    {
      ticker: '200001',
      name: '테스트ETF 대형주 D',
      overlapCount: 8,
      overlapNames: ['테스트종목A', '테스트종목B'],
      totalFee: 0.0009,
      netAssets: 310_000_000_000,
    },
    {
      ticker: '200002',
      name: '테스트ETF 성장주 E',
      overlapCount: 5,
      overlapNames: ['테스트종목A'],
      totalFee: 0.0045,
      netAssets: 52_000_000_000,
    },
    {
      ticker: '200003',
      name: '테스트ETF 배당주 F',
      overlapCount: 3,
      overlapNames: [],
      totalFee: 0.0029,
      netAssets: 18_000_000_000,
    },
  ],
}
