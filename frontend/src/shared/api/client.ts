import axios, { type AxiosError } from 'axios'

import { ApiError, NetworkError, type ProblemDetail } from './errors'

// baseURL 없이 /api 상대 경로로 호출한다. 로컬은 Vite 프록시, 배포는 Nginx가 BE로 넘긴다 (ADR 0017)
export const http = axios.create({ timeout: 10_000 })

// Access 토큰 첨부와 AUTH_TOKEN_EXPIRED 재발급은 인증 기능을 만들 때 여기에 추가한다
// (FE 컨벤션 6절 "인증 토큰과 재발급", configureAuth)

http.interceptors.response.use(
  (response) => response,
  (error: AxiosError<ProblemDetail>) => {
    throw toAppError(error)
  },
)

/** axios 오류를 ApiError·NetworkError로 바꾼다. 취소된 요청은 그대로 넘긴다 */
export function toAppError(error: AxiosError<ProblemDetail>): Error {
  if (axios.isCancel(error)) return error // 화면 이동 등으로 취소됨
  if (error.code === 'ECONNABORTED' || error.code === 'ETIMEDOUT')
    return new NetworkError('timeout')
  if (!error.response) return new NetworkError('offline')
  const problem = error.response.data
  return new ApiError(error.response.status, problem?.code ?? 'UNKNOWN', problem?.errors ?? [], {
    remainingAttempts: problem?.remainingAttempts,
    retryAfterSeconds: problem?.retryAfterSeconds,
  })
}
