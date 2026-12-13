import {
  AxiosError,
  AxiosHeaders,
  type AxiosResponse,
  type InternalAxiosRequestConfig,
} from 'axios'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { configureAuth, http } from './client'
import { ApiError, MemberAuthLostError, NetworkError } from './errors'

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
      getGeneration: () => 0,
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
      configureAuth({ getAccessToken: () => null, getGeneration: () => 0, refresh, onAuthFailure })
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
    configureAuth({
      getAccessToken: () => token,
      getGeneration: () => 0,
      refresh,
      onAuthFailure: vi.fn<() => void>(),
    })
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
    configureAuth({
      getAccessToken: () => null,
      getGeneration: () => 0,
      refresh,
      onAuthFailure: vi.fn<() => void>(),
    })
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
    configureAuth({
      getAccessToken: () => null,
      getGeneration: () => 0,
      refresh,
      onAuthFailure: vi.fn<() => void>(),
    })
    const adapter = vi.fn<(config: InternalAxiosRequestConfig) => Promise<AxiosResponse>>(
      (config: InternalAxiosRequestConfig) => Promise.reject(unauthorized(config)),
    )
    await expect(http.get('/api/v1/test', { adapter })).rejects.toMatchObject({
      code: 'AUTH_TOKEN_EXPIRED',
    })
    expect(refresh).toHaveBeenCalledTimes(1)
    expect(adapter).toHaveBeenCalledTimes(2)
  })

  it('재발급 실패 시 로그아웃하고 재로그인을 안내할 실패 원인을 넘긴다', async () => {
    const onAuthFailure = vi.fn<() => void>()
    configureAuth({
      getAccessToken: () => null,
      getGeneration: () => 0,
      refresh: vi
        .fn<() => Promise<string>>()
        .mockRejectedValue(new ApiError(401, 'AUTH_REFRESH_INVALID', [])),
      onAuthFailure,
    })
    await expect(
      http.get('/api/v1/test', { adapter: (config) => Promise.reject(unauthorized(config)) }),
    ).rejects.toMatchObject({ code: 'AUTH_REFRESH_INVALID' })
    expect(onAuthFailure).toHaveBeenCalledTimes(1)
  })

  it('잘못된 Access 토큰은 재발급 없이 로그아웃한다', async () => {
    const refresh = vi.fn<() => Promise<string>>()
    const onAuthFailure = vi.fn<() => void>()
    configureAuth({ getAccessToken: () => null, getGeneration: () => 0, refresh, onAuthFailure })
    await expect(
      http.get('/api/v1/test', {
        adapter: (config) => Promise.reject(unauthorized(config, 'AUTH_TOKEN_INVALID')),
      }),
    ).rejects.toMatchObject({ code: 'AUTH_TOKEN_INVALID' })
    expect(refresh).not.toHaveBeenCalled()
    expect(onAuthFailure).toHaveBeenCalledTimes(1)
  })
})

describe('인증 전환 중 요청', () => {
  it('새 계정의 만료 요청은 이전 계정의 재발급을 공유하지 않는다', async () => {
    let generation = 1
    let token = 'old-A'
    let finishA!: (token: string) => void
    const refresh = vi
      .fn<() => Promise<string>>()
      .mockImplementationOnce(
        () =>
          new Promise((resolve) => {
            finishA = resolve
          }),
      )
      .mockImplementationOnce(async () => (token = 'new-B'))
    const onAuthFailure = vi.fn<() => void>()
    configureAuth({
      getAccessToken: () => token,
      getGeneration: () => generation,
      refresh,
      onAuthFailure,
    })
    const adapter = vi.fn<(config: InternalAxiosRequestConfig) => Promise<AxiosResponse>>(
      async (config) => {
        if (config.headers.Authorization !== 'Bearer new-B') throw unauthorized(config)
        return { status: 200, data: 'B의 데이터', config, statusText: '', headers: {} }
      },
    )
    const previous = http.get('/api/v1/test', { adapter }).catch((error: unknown) => error)
    await vi.waitFor(() => expect(refresh).toHaveBeenCalledTimes(1))
    generation++
    token = 'old-B'
    await expect(http.get('/api/v1/test', { adapter })).resolves.toMatchObject({
      data: 'B의 데이터',
    })
    finishA('new-A')
    expect(await previous).toMatchObject({ code: 'ERR_CANCELED' })
    expect(refresh).toHaveBeenCalledTimes(2)
    expect(onAuthFailure).not.toHaveBeenCalled()
    expect(adapter).toHaveBeenCalledTimes(3)
  })

  it.each(['success', 'AUTH_TOKEN_INVALID', 'AUTH_TOKEN_EXPIRED'])(
    '이전 계정의 늦은 %s 응답은 취소하고 새 계정 인증을 변경하지 않는다',
    async (result) => {
      let generation = 1
      let finish!: () => void
      const refresh = vi.fn<() => Promise<string>>()
      const onAuthFailure = vi.fn<() => void>()
      configureAuth({
        getAccessToken: () => 'access',
        getGeneration: () => generation,
        refresh,
        onAuthFailure,
      })
      const adapter = vi.fn<(config: InternalAxiosRequestConfig) => Promise<AxiosResponse>>(
        (config) =>
          new Promise((resolve, reject) => {
            finish = () =>
              result === 'success'
                ? resolve({ status: 200, data: 'A의 데이터', config, statusText: '', headers: {} })
                : reject(unauthorized(config, result))
          }),
      )
      const request = http.get('/api/v1/test', { adapter })
      const outcome = request.catch((error: unknown) => error)
      await vi.waitFor(() => expect(adapter).toHaveBeenCalledOnce())
      generation++
      finish()
      expect(await outcome).toMatchObject({ code: 'ERR_CANCELED' })
      expect(refresh).not.toHaveBeenCalled()
      expect(onAuthFailure).not.toHaveBeenCalled()
      expect(adapter).toHaveBeenCalledOnce()
    },
  )

  it.each(['success', 'failure'])(
    '재발급 대기 중 계정이 바뀌면 이전 재발급 %s로 재전송하거나 로그아웃하지 않는다',
    async (result) => {
      let generation = 1
      let finish!: () => void
      const refresh = vi.fn<() => Promise<string>>(
        () =>
          new Promise((resolve, reject) => {
            finish = () =>
              result === 'success'
                ? resolve('A의 새 토큰')
                : reject(new ApiError(401, 'AUTH_REFRESH_INVALID', []))
          }),
      )
      const onAuthFailure = vi.fn<() => void>()
      configureAuth({
        getAccessToken: () => 'access',
        getGeneration: () => generation,
        refresh,
        onAuthFailure,
      })
      const adapter = vi.fn<(config: InternalAxiosRequestConfig) => Promise<AxiosResponse>>(
        (config) => Promise.reject(unauthorized(config)),
      )
      const request = http.get('/api/v1/test', { adapter })
      const outcome = request.catch((error: unknown) => error)
      await vi.waitFor(() => expect(refresh).toHaveBeenCalledOnce())
      generation++
      finish()
      expect(await outcome).toMatchObject({ code: 'ERR_CANCELED' })
      expect(onAuthFailure).not.toHaveBeenCalled()
      expect(adapter).toHaveBeenCalledOnce()
    },
  )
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

it('세션 잠금 안의 만료 요청은 자동 재발급하지 않는다', async () => {
  const refresh = vi.fn<() => Promise<string>>()
  configureAuth({
    getAccessToken: () => 'expired',
    getGeneration: () => 0,
    refresh,
    onAuthFailure: vi.fn<() => void>(),
  })
  await expect(
    http.delete('/api/v1/members/me', {
      skipAuthRefresh: true,
      adapter: (config) => Promise.reject(unauthorized(config)),
    }),
  ).rejects.toMatchObject({ code: 'AUTH_TOKEN_EXPIRED' })
  expect(refresh).not.toHaveBeenCalled()
})

it.each([false, true])(
  '폐기할 인증 응답의 쿠키 표식은 성공 응답에만 기록한다 (실패: %s)',
  async (failed) => {
    let generation = 0
    const publish = vi.fn<() => void>()
    configureAuth({
      getAccessToken: () => null,
      getGeneration: () => generation,
      refresh: vi.fn<() => Promise<string>>(),
      onAuthFailure: vi.fn<() => void>(),
    })
    const request = http.post(
      '/api/v1/auth/login',
      {},
      {
        onStaleAuthSuccess: publish,
        adapter: async (config) => {
          generation++
          if (failed) throw unauthorized(config, 'AUTH_LOGIN_FAILED')
          return {
            config,
            status: 200,
            statusText: 'OK',
            headers: {},
            data: { accessToken: 'stale' },
          }
        },
      },
    )
    await expect(request).rejects.toMatchObject({ code: 'ERR_CANCELED' })
    expect(publish).toHaveBeenCalledTimes(failed ? 0 : 1)
  },
)

describe('회원 전용 요청 (#194)', () => {
  function okAdapter() {
    return vi.fn<(config: InternalAxiosRequestConfig) => Promise<AxiosResponse>>(
      async (config: InternalAxiosRequestConfig) => ({
        status: 200,
        data: {},
        config,
        statusText: '',
        headers: {},
      }),
    )
  }

  it('Access 토큰이 없으면 보내지 않고 MemberAuthLostError로 거절한다', async () => {
    configureAuth({
      getAccessToken: () => null,
      getGeneration: () => 3,
      refresh: vi.fn<() => Promise<string>>(),
      onAuthFailure: vi.fn<() => void>(),
    })
    const adapter = okAdapter()
    await expect(
      http.post('/api/v1/test', {}, { memberAuthGeneration: 3, adapter }),
    ).rejects.toBeInstanceOf(MemberAuthLostError)
    expect(adapter).not.toHaveBeenCalled()
  })

  it('확인한 인증 세대와 현재 세대가 다르면 보내지 않는다', async () => {
    configureAuth({
      getAccessToken: () => 'other',
      getGeneration: () => 4,
      refresh: vi.fn<() => Promise<string>>(),
      onAuthFailure: vi.fn<() => void>(),
    })
    const adapter = okAdapter()
    await expect(
      http.post('/api/v1/test', {}, { memberAuthGeneration: 3, adapter }),
    ).rejects.toBeInstanceOf(MemberAuthLostError)
    expect(adapter).not.toHaveBeenCalled()
  })

  it('토큰과 세대가 맞으면 Bearer를 붙여 보낸다', async () => {
    configureAuth({
      getAccessToken: () => 'access',
      getGeneration: () => 3,
      refresh: vi.fn<() => Promise<string>>(),
      onAuthFailure: vi.fn<() => void>(),
    })
    const adapter = okAdapter()
    await http.post('/api/v1/test', {}, { memberAuthGeneration: 3, adapter })
    expect(adapter.mock.calls[0]![0].headers.Authorization).toBe('Bearer access')
  })

  it('옵션이 없는 요청은 토큰이 없어도 그대로 보낸다', async () => {
    configureAuth({
      getAccessToken: () => null,
      getGeneration: () => 3,
      refresh: vi.fn<() => Promise<string>>(),
      onAuthFailure: vi.fn<() => void>(),
    })
    const adapter = okAdapter()
    await http.post('/api/v1/test', {}, { adapter })
    expect(adapter).toHaveBeenCalledOnce()
  })

  it('만료되면 지금처럼 재발급한 토큰으로 한 번 다시 보낸다', async () => {
    let token = 'expired'
    configureAuth({
      getAccessToken: () => token,
      getGeneration: () => 3,
      refresh: vi.fn<() => Promise<string>>(async () => {
        token = 'fresh'
        return token
      }),
      onAuthFailure: vi.fn<() => void>(),
    })
    const adapter = vi.fn<(config: InternalAxiosRequestConfig) => Promise<AxiosResponse>>(
      async (config: InternalAxiosRequestConfig) => {
        if (config.headers.Authorization === 'Bearer expired') throw unauthorized(config)
        return { status: 200, data: {}, config, statusText: '', headers: {} }
      },
    )
    await http.post('/api/v1/test', {}, { memberAuthGeneration: 3, adapter })
    expect(adapter).toHaveBeenCalledTimes(2)
    expect(adapter.mock.calls[1]![0].headers.Authorization).toBe('Bearer fresh')
  })
})
