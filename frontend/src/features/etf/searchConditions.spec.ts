import { describe, expect, it } from 'vitest'
import { formatDrop, parseDrop, searchConditionLabel } from './searchConditions'

// 해석 조건 칩의 이름은 분류 태그 화면 표기와 같다 (MVP-L10 보충: 검색 중 목록 표시)
describe('searchConditionLabel', () => {
  it('자산 유형·투자 지역은 분류 태그와 같은 이름이다', () => {
    expect(searchConditionLabel({ key: 'assetClass', value: 'BOND' })).toBe('채권')
    expect(searchConditionLabel({ key: 'region', value: 'US' })).toBe('미국')
  })

  it('테마·운용사는 받은 이름 그대로다', () => {
    expect(searchConditionLabel({ key: 'theme', value: '반도체' })).toBe('반도체')
    expect(searchConditionLabel({ key: 'issuer', value: '테스트운용' })).toBe('테스트운용')
  })

  it('추종 배수는 레버리지·인버스, 환헤지는 환헤지·환노출이다', () => {
    expect(searchConditionLabel({ key: 'yieldMultiple', value: 'LEVERAGE' })).toBe('레버리지')
    expect(searchConditionLabel({ key: 'yieldMultiple', value: 'INVERSE' })).toBe('인버스')
    expect(searchConditionLabel({ key: 'currencyHedged', value: 'true' })).toBe('환헤지')
    expect(searchConditionLabel({ key: 'currencyHedged', value: 'false' })).toBe('환노출')
  })

  it('위험 수준 조건은 그 단계의 변동 라벨 이하로 보여준다', () => {
    expect(searchConditionLabel({ key: 'riskLevel', value: '5' })).toBe('변동 작음 이하')
    expect(searchConditionLabel({ key: 'riskLevel', value: '1' })).toBe('변동 매우 큼 이하')
  })

  it('정렬 조건은 총보수 낮은 순·분배율 높은 순이다', () => {
    expect(searchConditionLabel({ key: 'totalFee', value: null })).toBe('총보수 낮은 순')
    expect(searchConditionLabel({ key: 'distributionRate', value: null })).toBe('분배율 높은 순')
  })
})

// 뺀 조건은 URL `drop`에 쉼표로 남는다 (MVP-L10)
describe('parseDrop', () => {
  it('쉼표로 이은 조건 종류를 읽고, 모르는 값과 중복은 버린다', () => {
    expect(parseDrop('theme,distributionRate,unknown,theme')).toEqual(['theme', 'distributionRate'])
  })

  it('없거나 비면 빈 목록이다', () => {
    expect(parseDrop(undefined)).toEqual([])
    expect(parseDrop('')).toEqual([])
  })

  it('같은 이름이 여러 번 붙은 주소도 읽는다', () => {
    expect(parseDrop(['theme', 'region'])).toEqual(['theme', 'region'])
  })
})

describe('formatDrop', () => {
  it('뺀 조건을 쉼표로 잇고, 없으면 쿼리에서 뺀다', () => {
    expect(formatDrop(['theme', 'region'])).toBe('theme,region')
    expect(formatDrop([])).toBeUndefined()
  })
})
