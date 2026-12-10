import { afterEach, describe, expect, it } from 'vitest'
import { clearGuestResult, readGuestResult, saveGuestResult } from './guestResultStorage'
import type { GuestRiskProfileResult } from './types'

const result: GuestRiskProfileResult = {
  resultId: '00000000-0000-4000-8000-000000000001',
  profileType: 'S-M-I',
  investmentPeriod: '1년 안',
  interestTopic: '상관없음',
  riskLimit: 4,
  questionVersion: 1,
  axes: [
    { axis: 'SWING', side: 'S', reason: null },
    { axis: 'BASKET', side: 'M', reason: null },
    { axis: 'PAYOUT', side: 'I', reason: null },
  ],
}

afterEach(() => sessionStorage.clear())

describe('비회원 결과 보관 (ADR 0018)', () => {
  it('저장한 결과와 resultId를 같은 탭에서 그대로 읽는다', () => {
    saveGuestResult(result)
    expect(readGuestResult()).toEqual(result)
  })

  it('저장한 적이 없으면 없음으로 읽는다', () => {
    expect(readGuestResult()).toBeNull()
  })

  it('보관한 값이 깨졌거나 resultId가 없으면 없음으로 읽는다', () => {
    sessionStorage.setItem('riskProfile.guestResult', '{깨진 값')
    expect(readGuestResult()).toBeNull()
    sessionStorage.setItem('riskProfile.guestResult', JSON.stringify({ ...result, resultId: null }))
    expect(readGuestResult()).toBeNull()
  })

  it('지우면 없음으로 읽는다', () => {
    saveGuestResult(result)
    clearGuestResult()
    expect(readGuestResult()).toBeNull()
  })
})
