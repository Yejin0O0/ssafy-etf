import {
  AxiosError,
  AxiosHeaders,
  type AxiosResponse,
  type InternalAxiosRequestConfig,
} from 'axios'
import { describe, expect, it } from 'vitest'

import { http } from './client'
import { ApiError, NetworkError } from './errors'

const config = { headers: new AxiosHeaders() } as InternalAxiosRequestConfig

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
