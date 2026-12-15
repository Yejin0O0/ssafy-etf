import type { EtfRatingValue } from './types'

/**
 * 비회원이 고른 평가 선택 (#239). 로그인하고 같은 상세로 돌아오면 이 선택을 한 번 반영한다 (MVP-D08 보충, MVP-A03).
 * 카카오 로그인은 앱을 새로 띄우므로 같은 탭의 sessionStorage에 둔다. 읽기·쓰기·지우기는 이 모듈만 한다.
 * 선택은 로그인 안내에서 [로그인]을 눌렀을 때만 저장하고, 로그인을 마치지 않고 다른 곳으로 가면 지운다(pendingRatingGuard).
 */
export type PendingRating = {
  ticker: string
  /** 비회원이 누른 버튼. 같은 버튼 재클릭(취소)은 비회원에게 내 평가가 없어 따로 두지 않는다 */
  choice: EtfRatingValue
}

/** 저장할 때마다 다른 값을 붙여, 같은 선택을 다시 저장해도 앞 저장과 구분한다 */
let saveCount = 0

const STORAGE_KEY = 'etf.pendingRating'

/** 선택을 저장한다. 저장소가 막혔으면 이어서 반영하지 못할 뿐 로그인 이동은 막지 않는다 */
export function savePendingRating(pending: PendingRating) {
  try {
    saveCount += 1
    sessionStorage.setItem(
      STORAGE_KEY,
      JSON.stringify({ ...pending, savedAt: `${Date.now()}-${saveCount}` }),
    )
  } catch (error) {
    console.error(error)
  }
}

/**
 * 이 ETF의 선택을 꺼내고 지운다. 한 번만 반영한다. 없거나 깨졌거나 저장소가 막혔으면 없음이고,
 * 다른 ETF의 선택이면 반영하지 않고 지운다
 */
export function takePendingRating(ticker: string): EtfRatingValue | null {
  const pending = readAndRemove()
  return pending !== null && pending.ticker === ticker ? pending.choice : null
}

/** 지우지 않고 어느 ETF의 선택인지만 본다. 없거나 깨졌으면 null */
export function peekPendingRatingTicker(): string | null {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY)
    return raw ? (parse(raw)?.ticker ?? null) : null
  } catch (error) {
    console.error(error)
    return null
  }
}

/**
 * 지금 보관한 선택을 가리키는 값. 같은 선택이 그대로면 같고, 새로 저장했거나 지웠으면 달라진다(없으면 null).
 * 기다렸다가 지울 때 그사이 새로 저장한 선택을 지우지 않으려고 쓴다
 */
export function peekPendingRatingStamp(): string | null {
  try {
    return sessionStorage.getItem(STORAGE_KEY)
  } catch (error) {
    console.error(error)
    return null
  }
}

/** 보관한 선택을 버린다 */
export function clearPendingRating() {
  try {
    sessionStorage.removeItem(STORAGE_KEY)
  } catch (error) {
    console.error(error)
  }
}

function readAndRemove(): PendingRating | null {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY)
    if (!raw) return null
    sessionStorage.removeItem(STORAGE_KEY)
    return parse(raw)
  } catch (error) {
    console.error(error)
    return null
  }
}

function parse(raw: string): PendingRating | null {
  try {
    const value: unknown = JSON.parse(raw)
    return isPendingRating(value) ? value : null
  } catch (error) {
    console.error(error)
    return null
  }
}

function isPendingRating(value: unknown): value is PendingRating {
  if (typeof value !== 'object' || value === null) return false
  const v = value as Record<string, unknown>
  return (
    typeof v.ticker === 'string' &&
    v.ticker !== '' &&
    (v.choice === 'LIKE' || v.choice === 'DISLIKE')
  )
}
