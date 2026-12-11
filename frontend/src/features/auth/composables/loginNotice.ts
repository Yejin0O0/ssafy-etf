// 다른 화면이 로그인 화면으로 보내며 띄울 안내. 로그인 화면 주소의 notice 쿼리로 넘긴다

/** 비밀번호를 재설정한 뒤 (MVP-A04) */
export const PASSWORD_RESET_DONE = 'password-reset'

const NOTICES: Record<string, string> = {
  [PASSWORD_RESET_DONE]: '새 비밀번호로 로그인해 주세요',
}

/** notice 쿼리 값에 맞는 안내. 모르는 값이면 빈 문자열 */
export function loginNoticeMessage(notice: unknown): string {
  return typeof notice === 'string' ? (NOTICES[notice] ?? '') : ''
}
