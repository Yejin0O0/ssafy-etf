// 오류 응답 타입 (API 규약 6절). 생성 타입을 쓰지 않는 유일한 예외다 (FE 컨벤션 6절)
export type FieldError = { field: string; code: string; reason: string }
/** 일부 오류가 본문에 더 담는 값 (API 규약 7절) */
export type ProblemExtensions = {
  /** 이메일 인증 코드를 더 틀릴 수 있는 횟수 (AUTH_VERIFICATION_CODE_MISMATCH) */
  remainingAttempts?: number
  /** 다시 요청할 수 있을 때까지 남은 초 (TOO_MANY_REQUESTS) */
  retryAfterSeconds?: number
}
export type ProblemDetail = {
  status: number
  code: string
  detail?: string
  errors: FieldError[]
} & ProblemExtensions

/** 서버가 오류 응답(ProblemDetail)을 준 경우 */
export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly errors: FieldError[]
  readonly remainingAttempts?: number
  readonly retryAfterSeconds?: number

  constructor(
    status: number,
    code: string,
    errors: FieldError[],
    extensions: ProblemExtensions = {},
  ) {
    super(code)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.errors = errors
    this.remainingAttempts = extensions.remainingAttempts
    this.retryAfterSeconds = extensions.retryAfterSeconds
  }
}

/** 응답을 받지 못한 경우. 서버 오류와 구분해 안내한다 (FE 컨벤션 7절) */
export class NetworkError extends Error {
  readonly kind: 'offline' | 'timeout'

  constructor(kind: 'offline' | 'timeout') {
    super(kind)
    this.name = 'NetworkError'
    this.kind = kind
  }
}

/** 회원으로 확인한 요청을 보내려는 순간 로그인이 지워졌거나 인증 세대가 바뀌어 보내지 않은 경우 (#194) */
export class MemberAuthLostError extends Error {
  constructor() {
    super('member auth lost')
    this.name = 'MemberAuthLostError'
  }
}
