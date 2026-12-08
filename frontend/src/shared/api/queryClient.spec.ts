import { describe, expect, it } from 'vitest'

import { ApiError, NetworkError } from './errors'
import { createQueryClient } from './queryClient'
import { createAuthCanceledError } from './client'

function retry(error: Error, failureCount = 0) {
  const option = createQueryClient().getDefaultOptions().queries?.retry
  if (typeof option !== 'function') throw new Error('retry는 함수여야 한다')
  return option(failureCount, error)
}

describe('createQueryClient 재시도', () => {
  it('인증 전환으로 취소된 이전 계정의 조회를 다시 요청하지 않는다', () => {
    expect(retry(createAuthCanceledError())).toBe(false)
  })
  it('4xx는 다시 요청하지 않는다', () => {
    expect(retry(new ApiError(404, 'RESOURCE_NOT_FOUND', []))).toBe(false)
  })

  it('5xx와 네트워크 오류는 1회만 다시 요청한다', () => {
    expect(retry(new ApiError(500, 'INTERNAL_ERROR', []))).toBe(true)
    expect(retry(new NetworkError('offline'))).toBe(true)
    expect(retry(new NetworkError('offline'), 1)).toBe(false)
  })
})
