import { afterEach, describe, expect, it, vi } from 'vitest'
import {
  clearGuestResult,
  clearTransferMarks,
  clearTransferUncertain,
  forgetTransferResultId,
  isTransferDeclined,
  isTransferUncertain,
  markTransferUncertain,
  markTransferDeclined,
  readGuestResult,
  saveGuestResult,
} from './guestResultStorage'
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
  clearTransferMarks()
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

  it('보관한 값이 깨졌거나 resultId 자리가 없으면 없음으로 읽는다', () => {
    sessionStorage.setItem('riskProfile.guestResult', '{깨진 값')
    expect(readGuestResult()).toBeNull()
    const { resultId: __, ...noResultId } = result
    sessionStorage.setItem('riskProfile.guestResult', JSON.stringify(noResultId))
    expect(readGuestResult()).toBeNull()
    sessionStorage.setItem('riskProfile.guestResult', JSON.stringify({ ...result, resultId: 1 }))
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

describe('결과 이전용 resultId와 저장하지 않기 기록 (MVP-T12 보충)', () => {
  it('이전용 resultId만 지우면 결과는 탭에 남고 resultId는 없음(null)으로 읽는다', () => {
    saveGuestResult(result)
    forgetTransferResultId()
    expect(readGuestResult()).toEqual({ ...result, resultId: null })
    clearGuestResult()
    expect(JSON.parse(sessionStorage.getItem('riskProfile.guestResult') ?? 'null')).toBeNull()
  })

  it('새로고침한 뒤에도 지운 resultId는 없음으로 읽는다', () => {
    saveGuestResult(result)
    forgetTransferResultId()
    const stored = sessionStorage.getItem('riskProfile.guestResult')
    clearGuestResult()
    sessionStorage.setItem('riskProfile.guestResult', stored!)
    expect(readGuestResult()).toEqual({ ...result, resultId: null })
  })

  it('저장하지 않기를 고른 계정·결과만 다시 묻지 않는다. 다른 계정이나 다른 결과는 묻는다', () => {
    markTransferDeclined('7', result.resultId!)
    expect(isTransferDeclined('7', result.resultId!)).toBe(true)
    expect(isTransferDeclined('8', result.resultId!)).toBe(false)
    expect(isTransferDeclined('7', '00000000-0000-4000-8000-00000000000b')).toBe(false)
    markTransferDeclined('8', result.resultId!)
    expect(isTransferDeclined('7', result.resultId!)).toBe(true)
    expect(isTransferDeclined('8', result.resultId!)).toBe(true)
  })

  it('저장소를 쓸 수 없으면 저장하지 않기 기록은 이 화면에서만 기억한다', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    const blocked = () => {
      throw new DOMException('막힘', 'SecurityError')
    }
    vi.stubGlobal('sessionStorage', { getItem: blocked, setItem: blocked, removeItem: blocked })
    expect(() => markTransferDeclined('9', result.resultId!)).not.toThrow()
    expect(isTransferDeclined('9', result.resultId!)).toBe(true)
    vi.unstubAllGlobals()
  })

  it('저장소에 쓴 뒤 읽기가 막혀도 응답을 못 받은 저장 기록은 이 화면에서 기억하고, 확정되면 지운다', () => {
    markTransferUncertain('5', result.resultId!)
    vi.spyOn(console, 'error').mockImplementation(() => {})
    const blocked = () => {
      throw new DOMException('막힘', 'SecurityError')
    }
    vi.stubGlobal('sessionStorage', { getItem: blocked, setItem: blocked, removeItem: blocked })
    expect(isTransferUncertain('5', result.resultId!)).toBe(true)
    clearTransferUncertain('5', result.resultId!)
    expect(isTransferUncertain('5', result.resultId!)).toBe(false)
    vi.unstubAllGlobals()
  })
})
