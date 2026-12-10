import type { GuestRiskProfileResult } from './types'

// 비회원 결과와 resultId를 같은 탭의 sessionStorage에 둔다. 읽기·쓰기는 이 모듈만 한다 (ADR 0018).
// 결과 페이지(MVP-T05), 로그인 뒤 저장 선택(MVP-T12), 비회원 AI 추천 카드가 이 모듈을 읽는다
const STORAGE_KEY = 'riskProfile.guestResult'

export function saveGuestResult(result: GuestRiskProfileResult) {
  sessionStorage.setItem(STORAGE_KEY, JSON.stringify(result))
}

export function readGuestResult(): GuestRiskProfileResult | null {
  const raw = sessionStorage.getItem(STORAGE_KEY)
  if (!raw) return null
  try {
    const value: unknown = JSON.parse(raw)
    return isGuestResult(value) ? value : null
  } catch {
    return null
  }
}

export function clearGuestResult() {
  sessionStorage.removeItem(STORAGE_KEY)
}

function isGuestResult(value: unknown): value is GuestRiskProfileResult {
  if (typeof value !== 'object' || value === null) return false
  const v = value as Record<string, unknown>
  return (
    typeof v.resultId === 'string' && typeof v.profileType === 'string' && Array.isArray(v.axes)
  )
}
