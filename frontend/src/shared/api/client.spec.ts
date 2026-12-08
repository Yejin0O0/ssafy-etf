import {
  AxiosError,
  AxiosHeaders,
  type AxiosResponse,
  type InternalAxiosRequestConfig,
} from 'axios'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { configureAuth, http } from './client'
import { ApiError, NetworkError } from './errors'

const config = { headers: new AxiosHeaders() } as InternalAxiosRequestConfig

afterEach(() => configureAuth(null))

function unauthorized(config: InternalAxiosRequestConfig, code = 'AUTH_TOKEN_EXPIRED') {
  return new AxiosError('fail', 'ERR_BAD_REQUEST', config, undefined, {
    status: 401,
    data: { code },
    config,
    statusText: '',
    headers: {},
  })
}

describe('인증 요청', () => {
  it('Access 토큰이 있으면 Bearer를 붙이고 없으면 붙이지 않는다', async () => {
    let token: string | null = 'access'
    configureAuth({
      getAccessToken: () => token,
      refresh: vi.fn<() => Promise<string>>(),
      onAuthFailure: vi.fn<() => void>(),
    })
    const adapter = vi.fn<(config: InternalAxiosRequestConfig) => Promise<AxiosResponse>>(
      async (config: InternalAxiosRequestConfig) => ({
        status: 200,
        data: {},
        config,
        statusText: '',
        headers: {},
      }),
    )
    await http.get('/api/v1/test', { adapter })
    expect(adapter.mock.calls[0]![0].headers.Authorization).toBe('Bearer access')
    token = null
    await http.get('/api/v1/test', { adapter })
    expect(adapter.mock.calls[1]![0].headers.Authorization).toBeUndefined()
  })

  it.each(['AUTH_LOGIN_FAILED', 'AUTH_TOKEN_EXPIRED', 'AUTH_TOKEN_INVALID'])(
    '인증 API의 401 %s는 재발급하거나 로그아웃하지 않는다',
    async (code) => {
      const refresh = vi.fn<() => Promise<string>>()
      const onAuthFailure = vi.fn<() => void>()
      configureAuth({ getAccessToken: () => null, refresh, onAuthFailure })
      await expect(
        http.post(
          '/api/v1/auth/login',
          {},
          {
            adapter: (config) => Promise.reject(unauthorized(config, code)),
          },
        ),
      ).rejects.toMatchObject({ code })
      expect(refresh).not.toHaveBeenCalled()
      expect(onAuthFailure).not.toHaveBeenCalled()
    },
  )

  it('만료되면 재발급한 새 토큰으로 원래 요청을 한 번 다시 보낸다', async () => {
    let token = 'old'
    const refresh = vi.fn<() => Promise<string>>(async () => (token = 'new'))
    configureAuth({ getAccessToken: () => token, refresh, onAuthFailure: vi.fn<() => void>() })
    const adapter = vi.fn<(config: InternalAxiosRequestConfig) => Promise<AxiosResponse>>(
      async (config: InternalAxiosRequestConfig) => {
        if (config.headers.Authorization === 'Bearer old') throw unauthorized(config)
        return { status: 200, data: 'ok', config, statusText: '', headers: {} }
      },
    )
    const result = await http.get('/api/v1/test', { adapter })
    expect(result.data).toBe('ok')
    expect(refresh).toHaveBeenCalledTimes(1)
    expect(adapter).toHaveBeenCalledTimes(2)
    expect(adapter.mock.calls[1]![0].headers.Authorization).toBe('Bearer new')
  })

  it('동시에 만료된 요청은 재발급 하나를 함께 기다린다', async () => {
    let resolveRefresh!: (token: string) => void
    const refresh = vi.fn<() => Promise<string>>(
      () =>
        new Promise<string>((resolve) => {
          resolveRefresh = resolve
        }),
    )
    configureAuth({ getAccessToken: () => null, refresh, onAuthFailure: vi.fn<() => void>() })
    const adapter = vi.fn<(config: InternalAxiosRequestConfig) => Promise<AxiosResponse>>(
      async (config: InternalAxiosRequestConfig) => {
        if (config.headers.Authorization !== 'Bearer new') throw unauthorized(config)
        return { status: 200, data: 'ok', config, statusText: '', headers: {} }
      },
    )
    const requests = [http.get('/api/v1/one', { adapter }), http.get('/api/v1/two', { adapter })]
    await vi.waitFor(() => expect(refresh).toHaveBeenCalledTimes(1))
    resolveRefresh('new')
    await Promise.all(requests)
    expect(refresh).toHaveBeenCalledTimes(1)
    expect(adapter).toHaveBeenCalledTimes(4)
  })

  it('다시 보낸 요청이 또 만료돼도 추가 재발급하지 않는다', async () => {
    const refresh = vi.fn<() => Promise<string>>(async () => 'new')
    configureAuth({ getAccessToken: () => null, refresh, onAuthFailure: vi.fn<() => void>() })
    const adapter = vi.fn<(config: InternalAxiosRequestConfig) => Promise<AxiosResponse>>(
      (config: InternalAxiosRequestConfig) => Promise.reject(unauthorized(config)),
    )
    await expect(http.get('/api/v1/test', { adapter })).rejects.toMatchObject({
      code: 'AUTH_TOKEN_EXPIRED',
    })
    expect(refresh).toHaveBeenCalledTimes(1)
    expect(adapter).toHaveBeenCalledTimes(2)
  })

  it('재발급 실패 시 로그아웃하고 원래 만료 오류를 넘긴다', async () => {
    const onAuthFailure = vi.fn<() => void>()
    configureAuth({
      getAccessToken: () => null,
      refresh: vi
        .fn<() => Promise<string>>()
        .mockRejectedValue(new ApiError(401, 'AUTH_REFRESH_INVALID', [])),
      onAuthFailure,
    })
    await expect(
      http.get('/api/v1/test', { adapter: (config) => Promise.reject(unauthorized(config)) }),
    ).rejects.toMatchObject({ code: 'AUTH_TOKEN_EXPIRED' })
    expect(onAuthFailure).toHaveBeenCalledTimes(1)
  })

  it('잘못된 Access 토큰은 재발급 없이 로그아웃한다', async () => {
    const refresh = vi.fn<() => Promise<string>>()
    const onAuthFailure = vi.fn<() => void>()
    configureAuth({ getAccessToken: () => null, refresh, onAuthFailure })
    await expect(
      http.get('/api/v1/test', {
        adapter: (config) => Promise.reject(unauthorized(config, 'AUTH_TOKEN_INVALID')),
      }),
    ).rejects.toMatchObject({ code: 'AUTH_TOKEN_INVALID' })
    expect(refresh).not.toHaveBeenCalled()
    expect(onAuthFailure).toHaveBeenCalledTimes(1)
  })
})

function failWith(error: AxiosError) {
  return http.get('/api/v1/test', { adapter: () => Promise.reject(error) })
}

describe('http', () => {
  it('오류 응답(ProblemDetail)은 ApiError로 바꾼다', async () => {
    const response = {
      status: 400,
      data: {
        status: 400,
        code: 'INVALID_INPUT',
        errors: [{ field: 'email', code: 'INVALID_FORMAT', reason: '' }],
      },
      config,
    } as AxiosResponse
    const error = new AxiosError('fail', 'ERR_BAD_REQUEST', config, undefined, response)

    const result = await failWith(error).catch((e: unknown) => e)

    expect(result).toBeInstanceOf(ApiError)
    expect(result).toMatchObject({
      status: 400,
      code: 'INVALID_INPUT',
      errors: [{ field: 'email' }],
    })
  })

  it('남은 횟수와 다시 요청까지 남은 초를 ApiError에 담는다 (MVP-A01)', async () => {
    const response = {
      status: 400,
      data: {
        status: 400,
        code: 'AUTH_VERIFICATION_CODE_MISMATCH',
        errors: [],
        remainingAttempts: 3,
        retryAfterSeconds: 42,
      },
      config,
    } as AxiosResponse
    const error = new AxiosError('fail', 'ERR_BAD_REQUEST', config, undefined, response)

    await expect(failWith(error)).rejects.toMatchObject({
      code: 'AUTH_VERIFICATION_CODE_MISMATCH',
      remainingAttempts: 3,
      retryAfterSeconds: 42,
    })
  })

  it('본문에 code가 없으면 UNKNOWN과 빈 errors로 둔다', async () => {
    const response = { status: 502, data: '<html>', config } as AxiosResponse
    const error = new AxiosError('fail', 'ERR_BAD_RESPONSE', config, undefined, response)

    await expect(failWith(error)).rejects.toMatchObject({
      status: 502,
      code: 'UNKNOWN',
      errors: [],
    })
  })

  it('시간 초과는 NetworkError(timeout)로 바꾼다', async () => {
    const result = await failWith(new AxiosError('timeout', 'ECONNABORTED', config)).catch(
      (e: unknown) => e,
    )

    expect(result).toBeInstanceOf(NetworkError)
    expect(result).toMatchObject({ kind: 'timeout' })
  })

  it('응답이 없으면 NetworkError(offline)로 바꾼다', async () => {
    const result = await failWith(new AxiosError('Network Error', 'ERR_NETWORK', config)).catch(
      (e: unknown) => e,
    )

    expect(result).toBeInstanceOf(NetworkError)
    expect(result).toMatchObject({ kind: 'offline' })
  })
})
