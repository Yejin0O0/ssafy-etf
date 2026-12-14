import { describe, expect, it } from 'vitest'

import { distributionFrequencyLabel } from './distributionLabels'

describe('distributionFrequencyLabel', () => {
  it('월·분기·반기·연은 그 이름이다', () => {
    expect(distributionFrequencyLabel('MONTHLY')).toBe('월')
    expect(distributionFrequencyLabel('QUARTERLY')).toBe('분기')
    expect(distributionFrequencyLabel('SEMI_ANNUAL')).toBe('반기')
    expect(distributionFrequencyLabel('ANNUAL')).toBe('연')
  })

  it('NONE은 분배 없음이다', () => {
    expect(distributionFrequencyLabel('NONE')).toBe('분배 없음')
  })

  it('null은 정보 미확인이라 분배 없음과 구분한다', () => {
    expect(distributionFrequencyLabel(null)).toBe('정보 미확인')
  })

  it('UNDETERMINED(판단 불가)는 주기 칸을 숨기려고 null을 돌려준다', () => {
    expect(distributionFrequencyLabel('UNDETERMINED')).toBeNull()
  })
})
