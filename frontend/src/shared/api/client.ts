import axios, { type AxiosError, type InternalAxiosRequestConfig } from 'axios'

import { ApiError, MemberAuthLostError, NetworkError, type ProblemDetail } from './errors'

// baseURL 없이 /api 상대 경로로 호출한다. 로컬은 Vite 프록시, 배포는 Nginx가 BE로 넘긴다 (ADR 0017)
export const http = axios.create({ timeout: 10_000 })

const AUTH_PATH = '/api/v1/auth/'

declare module 'axios' {
  interface AxiosRequestConfig {
    /** 세션 잠금 안에서는 자동 재발급 대신 호출자가 잠금 밖에서 재발급한다. */
    skipAuthRefresh?: boolean
    /** 로그인과 독립적인 일회용 링크 요청의 완료를 세대 변경 뒤에도 전달한다. */
    authIndependent?: boolean
    /** 성공한 인증 쿠키 응답의 Access가 세대 검증으로 폐기돼도 쿠키 변경 표식은 기록한다. */
    onStaleAuthSuccess?: () => void
    /** 전송한 요청의 응답이나 전송 오류를 인증 세대 변경으로 폐기할 때 호출한다. */
    onStaleAuthResponse?: () => void
    /**
     * 회원 전용 요청. 회원으로 확인할 때의 인증 세대를 넘긴다. 보낼 때 Access 토큰이 없거나 세대가 다르면
     * 토큰 없이 보내지 않고 MemberAuthLostError로 거절한다 (#194)
     */
    memberAuthGeneration?: number
  }
}

type AuthHandlers = {
  getAccessToken: () => string | null
  getGeneration: () => number
  refresh: () => Promise<string>
  onAuthFailure: () => void
}

let auth: AuthHandlers | null = null
let authContext = 0
type AuthRequestConfig = InternalAxiosRequestConfig & {
  _retried?: boolean
  _authContext?: number
  _authGeneration?: number
}

let refreshing: { handlers: AuthHandlers; generation: number; promise: Promise<string> } | null =
  null

export function configureAuth(handlers: AuthHandlers | null) {
  auth = handlers
  authContext++
  refreshing = null
}

export function createAuthCanceledError() {
  return new axios.CanceledError('인증 상태가 변경되어 이전 요청을 취소했습니다.')
}

export function isRequestCanceled(error: unknown) {
  return axios.isCancel(error)
}

function assertCurrentAuth(config: AuthRequestConfig | undefined, onStale?: () => void) {
  if (config?.authIndependent || config?._authGeneration === undefined) return
  if (config._authContext !== authContext || config._authGeneration !== auth?.getGeneration()) {
    onStale?.()
    throw createAuthCanceledError()
  }
}

http.interceptors.request.use((config: AuthRequestConfig) => {
  assertCurrentAuth(config)
  config._authContext = authContext
  config._authGeneration = auth?.getGeneration()
  const token = auth?.getAccessToken()
  if (
    config.memberAuthGeneration !== undefined &&
    (!token || config._authGeneration !== config.memberAuthGeneration)
  ) {
    throw new MemberAuthLostError()
  }
  if (token && !config.authIndependent) config.headers.Authorization = `Bearer ${token}`
  else if (!config._retried) config.headers.delete('Authorization')
  return config
})

http.interceptors.response.use(
  (response) => {
    try {
      assertCurrentAuth(response.config, response.config.onStaleAuthResponse)
    } catch (error) {
      // 브라우저가 이미 적용한 Set-Cookie는 오래된 Access 응답을 버려도 되돌릴 수 없다.
      response.config.onStaleAuthSuccess?.()
      throw error
    }
    return response
  },
  async (error: AxiosError<ProblemDetail>) => {
    const handlers = auth
    const config = error.config as AuthRequestConfig | undefined
    assertCurrentAuth(config, config?.onStaleAuthResponse)
    const code = error.response?.status === 401 ? error.response.data?.code : undefined
    const isAuthApi = config?.url?.startsWith(AUTH_PATH) ?? false

    if (
      code === 'AUTH_TOKEN_EXPIRED' &&
      handlers &&
      config &&
      !config._retried &&
      !isAuthApi &&
      !config.skipAuthRefresh
    ) {
      config._retried = true
      const generation = handlers.getGeneration()
      if (refreshing?.handlers !== handlers || refreshing.generation !== generation) {
        // 같은 인증 세대의 요청만 재발급 하나를 함께 기다린다
        const promise = Promise.resolve()
          .then(() => handlers.refresh())
          .catch((cause: unknown) => {
            assertCurrentAuth(config)
            handlers.onAuthFailure()
            throw cause
          })
          .finally(() => {
            if (refreshing?.promise === promise) refreshing = null
          })
        refreshing = { handlers, generation, promise }
      }
      const token = await refreshing.promise
      assertCurrentAuth(config)
      config.headers.Authorization = `Bearer ${token}`
      return http(config)
    }
    if (code === 'AUTH_TOKEN_INVALID' && !isAuthApi) handlers?.onAuthFailure()
    throw toAppError(error)
  },
)

/** axios 오류를 ApiError·NetworkError로 바꾼다. 취소된 요청은 그대로 넘긴다 */
export function toAppError(error: AxiosError<ProblemDetail>): Error {
  if (axios.isCancel(error)) return error // 화면 이동 등으로 취소됨
  // 요청 인터셉터가 보내기 전에 거절한 회원 전용 요청이다
  if (error instanceof MemberAuthLostError) return error
  if (error.code === 'ECONNABORTED' || error.code === 'ETIMEDOUT')
    return new NetworkError('timeout')
  if (!error.response) return new NetworkError('offline')
  const problem = error.response.data
  return new ApiError(error.response.status, problem?.code ?? 'UNKNOWN', problem?.errors ?? [], {
    remainingAttempts: problem?.remainingAttempts,
    retryAfterSeconds: problem?.retryAfterSeconds,
  })
}
