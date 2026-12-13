import type { GuestRiskProfileResult } from './types'

// 비회원 결과와 resultId를 같은 탭의 sessionStorage에 둔다. 읽기·쓰기는 이 모듈만 한다 (ADR 0018).
// 결과 이전을 서버가 확정 거부하면 resultId만 null로 바꾸고 결과는 남긴다
// 결과 페이지(MVP-T05), 로그인 뒤 저장 선택(MVP-T12), 비회원 AI 추천 카드가 이 모듈을 읽는다
const STORAGE_KEY = 'riskProfile.guestResult'

// 이 페이지에서 마지막으로 저장한 결과. 탭 저장소에 쓰지 못해도(막힘·가득 참) 새로고침 전까지는
// 결과 화면이 방금 결과를 읽는다. 새로고침하면 사라진다
let latest: GuestRiskProfileResult | null = null

// 탭 저장소의 이전 결과는 먼저 지운다. 새 결과를 쓰지 못한 채 새로고침해도 이전 결과가 방금 결과처럼 읽히지 않는다.
// 쓰기에 실패하면 던진다
export function saveGuestResult(result: GuestRiskProfileResult) {
  latest = result
  sessionStorage.removeItem(STORAGE_KEY)
  sessionStorage.setItem(STORAGE_KEY, JSON.stringify(result))
}

export function readGuestResult(): GuestRiskProfileResult | null {
  if (latest) return latest
  // 저장소가 막혔거나 값이 깨졌으면 결과가 없는 것으로 본다
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY)
    if (!raw) return null
    const value: unknown = JSON.parse(raw)
    return isGuestResult(value) ? value : null
  } catch (error) {
    console.error(error)
    return null
  }
}

/**
 * 서버가 결과 이전을 확정 거부하면 이전용 resultId만 지운다. 화면 표시용 결과는 탭에 남는다 (MVP-T12 보충, ADR 0018).
 * 저장소에 쓰지 못해도 이 페이지에서는 지운 것으로 읽는다
 */
export function forgetTransferResultId() {
  const current = readGuestResult()
  if (!current) return
  latest = { ...current, resultId: null }
  try {
    sessionStorage.setItem(STORAGE_KEY, JSON.stringify(latest))
  } catch (error) {
    console.error(error)
  }
}

const DECLINED_KEY = 'riskProfile.transferDeclined'
// 저장소에 쓰지 못했을 때만 쓰는 이 페이지의 기록
const declinedInPage = new Set<string>()
const declinedEntry = (memberId: string, resultId: string) => `${memberId}:${resultId}`

/** [저장하지 않기]를 고른 계정·결과. 같은 탭에서 다시 묻지 않는다 (MVP-T12 보충 5) */
export function markTransferDeclined(memberId: string, resultId: string) {
  const entry = declinedEntry(memberId, resultId)
  try {
    const entries = readDeclined()
    if (!entries.includes(entry))
      sessionStorage.setItem(DECLINED_KEY, JSON.stringify([...entries, entry]))
  } catch (error) {
    console.error(error)
    declinedInPage.add(entry)
  }
}

export function isTransferDeclined(memberId: string, resultId: string) {
  const entry = declinedEntry(memberId, resultId)
  if (declinedInPage.has(entry)) return true
  try {
    return readDeclined().includes(entry)
  } catch (error) {
    console.error(error)
    return false
  }
}

function readDeclined(): string[] {
  const value: unknown = JSON.parse(sessionStorage.getItem(DECLINED_KEY) ?? '[]')
  return Array.isArray(value) ? value.filter((v): v is string => typeof v === 'string') : []
}

export function clearGuestResult() {
  latest = null
  try {
    sessionStorage.removeItem(STORAGE_KEY)
  } catch (error) {
    console.error(error)
  }
}

// 결과 페이지·저장 선택·비회원 추천 카드가 믿고 쓰도록 모양을 확인한다
function isGuestResult(value: unknown): value is GuestRiskProfileResult {
  if (typeof value !== 'object' || value === null) return false
  const v = value as Record<string, unknown>
  return (
    (typeof v.resultId === 'string' || v.resultId === null) &&
    typeof v.profileType === 'string' &&
    typeof v.investmentPeriod === 'string' &&
    typeof v.interestTopic === 'string' &&
    typeof v.riskLimit === 'number' &&
    typeof v.questionVersion === 'number' &&
    Array.isArray(v.axes) &&
    v.axes.every(isAxis)
  )
}

function isAxis(value: unknown) {
  if (typeof value !== 'object' || value === null) return false
  const a = value as Record<string, unknown>
  return typeof a.axis === 'string' && typeof a.side === 'string'
}
