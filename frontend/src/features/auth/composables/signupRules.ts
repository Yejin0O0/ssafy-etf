// 이메일 회원가입 화면의 입력 규칙 (MVP-A01). 서버도 같은 규칙으로 다시 확인한다(BE PasswordRule)

const PASSWORD_MIN_LENGTH = 8
const PASSWORD_MAX_LENGTH = 64

/** 앞뒤 공백을 지우고 영문만 소문자로 바꾼다. 서버의 이메일 정규화와 같다 */
function normalizeEmail(value: string): string {
  return value.trim().replace(/[A-Z]/g, (ch) => ch.toLowerCase())
}

function isSameAsEmail(password: string, email: string): boolean {
  return normalizeEmail(password) === normalizeEmail(email)
}

/** 8~64자(UTF-8 72바이트 이하), 영문과 숫자 각각 1자 이상(특수문자 선택), 이메일과 다른 비밀번호 */
export function isValidPassword(password: string, email: string): boolean {
  const length = [...password].length
  return (
    length >= PASSWORD_MIN_LENGTH &&
    length <= PASSWORD_MAX_LENGTH &&
    new TextEncoder().encode(password).length <= 72 &&
    /[A-Za-z]/.test(password) &&
    /[0-9]/.test(password) &&
    !isSameAsEmail(password, email)
  )
}

export type SignupForm = {
  /** 인증한 이메일 */
  email: string
  /** 이메일 인증 코드가 맞았을 때 받은 인증 증표. 아직이면 null */
  verificationProof: string | null
  password: string
  passwordConfirm: string
  isNicknameAvailable: boolean
  agreedToTerms: boolean
  agreedToPrivacy: boolean
  agreedToAge14: boolean
}

export type SignupFormErrors = {
  password?: string
  passwordConfirm?: string
  canSubmit: boolean
}

/** 입력 아래에 보여줄 오류와 가입 버튼을 누를 수 있는지. 아직 비어 있는 칸에는 오류를 보여주지 않는다 */
export function getSignupFormErrors(form: SignupForm): SignupFormErrors {
  const errors: SignupFormErrors = { canSubmit: false }
  if (form.password && !isValidPassword(form.password, form.email)) {
    errors.password = isSameAsEmail(form.password, form.email)
      ? '이메일과 다른 비밀번호를 써 주세요'
      : '8~64자(UTF-8 72바이트 이하), 영문과 숫자를 함께 넣어 주세요'
  }
  if (form.passwordConfirm && form.passwordConfirm !== form.password) {
    errors.passwordConfirm = '비밀번호가 같지 않아요'
  }
  errors.canSubmit =
    form.verificationProof !== null &&
    isValidPassword(form.password, form.email) &&
    form.passwordConfirm === form.password &&
    form.isNicknameAvailable &&
    form.agreedToTerms &&
    form.agreedToPrivacy &&
    form.agreedToAge14
  return errors
}
