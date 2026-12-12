/**
 * 결과 페이지가 보여 줄 결과 (MVP-T06 진입 표, MVP-T12 보충 5).
 * - account: 계정에 저장된 결과
 * - guest: 비회원의 탭 결과
 * - unsavedGuest: 회원이 보는, 계정에 저장하지 않은 탭 결과
 */
export type ResultSource = 'account' | 'guest' | 'unsavedGuest'

type Entry = {
  isLoggedIn: boolean
  /** 주소의 view 쿼리. 회원의 계정 결과 선택은 `account`로 남긴다 */
  view: unknown
  hasGuestResult: boolean
}

export function pickResultSource({ isLoggedIn, view, hasGuestResult }: Entry): ResultSource {
  if (!isLoggedIn) return 'guest'
  if (view === 'account') return 'account'
  return hasGuestResult ? 'unsavedGuest' : 'account'
}
