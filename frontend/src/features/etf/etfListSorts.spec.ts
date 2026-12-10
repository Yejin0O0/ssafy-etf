import { describe, expect, it } from 'vitest'
import { ETF_LIST_DEFAULT_SORT, ETF_LIST_SORTS, parseEtfListSort } from './etfListSorts'

// 일반 목록 정렬 네 가지와 화면 라벨·한 줄 설명 (MVP-L08, 용어집 순자산총액순·총보수 낮은 순·등락률 높은 순·거래대금순)
describe('ETF_LIST_SORTS', () => {
  it('순자산총액순(기본)·총보수 낮은 순·등락률 높은 순·거래대금순을 화면 라벨과 한 줄 설명으로 보여준다', () => {
    expect(ETF_LIST_SORTS).toEqual([
      {
        value: 'netAssets,desc',
        label: '투자금 많은 순',
        description: '사람들이 많이 투자한 ETF부터',
      },
      {
        value: 'totalFee,asc',
        label: '수수료 싼 순',
        description: '1년 동안 떼는 비용이 적은 ETF부터',
      },
      {
        value: 'changeRate,desc',
        label: '최근 많이 오른 순',
        description: '직전 거래일보다 많이 오른 ETF부터',
      },
      {
        value: 'tradeValue,desc',
        label: '거래 많은 순',
        description: '최근 거래일에 많이 사고판 ETF부터',
      },
    ])
  })

  it('기본 정렬은 순자산총액순이다', () => {
    expect(ETF_LIST_DEFAULT_SORT).toBe('netAssets,desc')
  })
})

// URL 쿼리 sort를 목록 API 정렬 값으로 읽는다 (화면 주소 /etfs?sort=…)
describe('parseEtfListSort', () => {
  it('지원하는 정렬 값은 그대로 쓴다', () => {
    expect(parseEtfListSort('tradeValue,desc')).toBe('tradeValue,desc')
  })

  it('쿼리가 없으면 기본 정렬이다', () => {
    expect(parseEtfListSort(undefined)).toBe('netAssets,desc')
  })

  it('지원하지 않는 값, 여러 개, 검색어 없는 관련도순이면 기본 정렬이다', () => {
    expect(parseEtfListSort('name,asc')).toBe('netAssets,desc')
    expect(parseEtfListSort('relevance')).toBe('netAssets,desc')
    expect(parseEtfListSort(['totalFee,asc', 'tradeValue,desc'])).toBe('netAssets,desc')
  })

  it('객체 기본 속성 이름(toString 등)도 기본 정렬이다', () => {
    expect(parseEtfListSort('toString')).toBe('netAssets,desc')
    expect(parseEtfListSort('constructor')).toBe('netAssets,desc')
  })
})
