import { afterEach, describe, expect, it, vi } from 'vitest'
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

afterEach(() => {
  clearGuestResult()
  sessionStorage.clear()
})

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
    const { riskLimit: _, ...noRiskLimit } = result
    sessionStorage.setItem('riskProfile.guestResult', JSON.stringify(noRiskLimit))
    expect(readGuestResult()).toBeNull()
    sessionStorage.setItem('riskProfile.guestResult', JSON.stringify({ ...result, axes: [{}] }))
    expect(readGuestResult()).toBeNull()
  })

  it('지우면 없음으로 읽는다', () => {
    saveGuestResult(result)
    clearGuestResult()
    expect(readGuestResult()).toBeNull()
  })

  it('저장소를 읽거나 지울 수 없으면 결과가 없는 것으로 본다', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    const blocked = () => {
      throw new DOMException('막힘', 'SecurityError')
    }
    vi.stubGlobal('sessionStorage', { getItem: blocked, setItem: blocked, removeItem: blocked })
    expect(readGuestResult()).toBeNull()
    expect(() => clearGuestResult()).not.toThrow()
    vi.unstubAllGlobals()
  })

  it('새 결과를 탭 저장소에 쓰지 못해도 이 화면에서는 이전 결과가 아닌 새 결과를 읽는다', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    const store = new Map<string, string>()
    let full = false
    vi.stubGlobal('sessionStorage', {
      getItem: (key: string) => store.get(key) ?? null,
      setItem: (key: string, value: string) => {
        if (full) throw new DOMException('가득 참', 'QuotaExceededError')
        store.set(key, value)
      },
      removeItem: (key: string) => store.delete(key),
    })
    saveGuestResult(result)
    full = true

    const newer = { ...result, resultId: '00000000-0000-4000-8000-00000000000b' }
    expect(() => saveGuestResult(newer)).toThrow('가득 참')
    expect(readGuestResult()).toEqual(newer)
    vi.unstubAllGlobals()
  })
})
