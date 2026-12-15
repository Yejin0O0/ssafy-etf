// 로그인 뒤 돌아갈 곳 (MVP-A03). 카카오에 다녀오면 앱이 새로 뜨므로 sessionStorage에 둔다 (인증 설계 04).
// 서비스 안의 경로(`/`로 시작)만 받는다. 외부 주소는 버리고 호출한 쪽이 기본 위치로 보낸다.
const STORAGE_KEY = 'etf-return-to'
// 돌아가 봐야 다시 인증 화면이라 루프가 되는 주소. 비밀번호 재설정은 링크의 토큰을 다른 주소·기록에 옮기지 않게 뺀다
const AUTH_PAGES = /^\/(login|signup|auth|password)(\/|\?|#|$)/i
// 제어 문자와 백슬래시(0x5c)는 브라우저가 `/`로 바꿔 읽어 외부 주소가 될 수 있다
const hasUnsafeChar = (value: string) =>
  [...value].some((char) => [0x5c, 0x7f].includes(char.charCodeAt(0)) || char.charCodeAt(0) <= 0x1f)

export function allowedReturnPath(value: unknown): string | null {
  if (typeof value !== 'string') return null
  if (!value.startsWith('/') || value.startsWith('//')) return null
  if (hasUnsafeChar(value) || AUTH_PAGES.test(value)) return null
  return value
}

/** 로그인·가입을 마친 뒤 갈 곳. 돌아갈 곳이 없으면 ETF 목록으로 간다(랜딩 `/`은 거치지 않는다, ADR 0032) */
export function afterLoginPath(returnTo: unknown): string {
  return allowedReturnPath(returnTo) ?? '/etfs'
}

/** 로그인·가입 화면 주소. 허용하는 돌아갈 곳이 있으면 `returnTo`로 이어 붙인다 */
export function authPagePath(path: '/login' | '/signup', returnTo: unknown): string {
  const allowed = allowedReturnPath(returnTo)
  return allowed ? `${path}?returnTo=${encodeURIComponent(allowed)}` : path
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
