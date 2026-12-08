import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios'

import { ApiError, NetworkError, type ProblemDetail } from './errors'

// baseURL 없이 /api 상대 경로로 호출한다. 로컬은 Vite 프록시, 배포는 Nginx가 BE로 넘긴다 (ADR 0017)
export const http = axios.create({ timeout: 10_000 })

const AUTH_PATH = '/api/v1/auth/'

type AuthHandlers = {
  getAccessToken: () => string | null
  refresh: () => Promise<string>
  onAuthFailure: () => void
}

let auth: AuthHandlers | null = null
let refreshing: Promise<string> | null = null

export function configureAuth(handlers: AuthHandlers | null) {
  auth = handlers
}

http.interceptors.request.use((config) => {
  const token = auth?.getAccessToken()
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

http.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ProblemDetail>) => {
    const handlers = auth
    const config = error.config as (InternalAxiosRequestConfig & { _retried?: boolean }) | undefined
    const code = error.response?.status === 401 ? error.response.data?.code : undefined
    const isAuthApi = config?.url?.startsWith(AUTH_PATH) ?? false

    if (code === 'AUTH_TOKEN_EXPIRED' && handlers && config && !config._retried && !isAuthApi) {
      config._retried = true
      try {
        // 동시에 만료된 요청은 재발급 하나를 함께 기다린다
        refreshing ??= handlers
          .refresh()
          .catch((cause: unknown) => {
            handlers.onAuthFailure()
            throw cause
          })
          .finally(() => {
            refreshing = null
          })
        const token = await refreshing
        config.headers.Authorization = `Bearer ${token}`
        return http(config)
      } catch {
        // 재발급 실패의 로그아웃은 공유 Promise에서 한 번 처리하고 원래 오류를 넘긴다
      }
    }
    if (code === 'AUTH_TOKEN_INVALID' && !isAuthApi) handlers?.onAuthFailure()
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
