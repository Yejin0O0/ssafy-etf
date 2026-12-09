// 로그인 뒤 돌아갈 곳 (MVP-A03). 카카오에 다녀오면 앱이 새로 뜨므로 sessionStorage에 둔다 (인증 설계 04).
// 지금은 내 정보(/me)와 커뮤니티 목록(/community, 팔로잉 탭 MVP-C20)만 허용하는 임시 가드다.
// 서비스 안 경로 전체로 넓히는 일은 .scratch/auth/issues/06-login-prompt-and-return.md에서 다룬다
const STORAGE_KEY = 'etf-return-to'
const COMMUNITY_LIST = /^\/community(\?|$)/

export function allowedReturnPath(value: unknown): string | null {
  if (typeof value !== 'string') return null
  return value === '/me' || COMMUNITY_LIST.test(value) ? value : null
}

/** 카카오로 떠나기 전에 부른다. 허용하지 않는 값이면 앞서 보관한 값도 지운다 */
export function storeReturnTo(value: unknown) {
  const path = allowedReturnPath(value)
  if (path) sessionStorage.setItem(STORAGE_KEY, path)
  else sessionStorage.removeItem(STORAGE_KEY)
}

/** 보관한 돌아갈 곳을 꺼내고 지운다 */
export function takeReturnTo(): string | null {
  const path = allowedReturnPath(sessionStorage.getItem(STORAGE_KEY))
  sessionStorage.removeItem(STORAGE_KEY)
  return path
}
