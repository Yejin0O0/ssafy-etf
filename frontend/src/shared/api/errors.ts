// 오류 응답 타입 (API 규약 6절). 생성 타입을 쓰지 않는 유일한 예외다 (FE 컨벤션 6절)
export type FieldError = { field: string; code: string; reason: string }
export type ProblemDetail = { status: number; code: string; detail?: string; errors: FieldError[] }

/** 서버가 오류 응답(ProblemDetail)을 준 경우 */
export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly errors: FieldError[]

  constructor(status: number, code: string, errors: FieldError[]) {
    super(code)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.errors = errors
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
