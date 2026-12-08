import { QueryCache, QueryClient } from '@tanstack/vue-query'

import { ApiError, NetworkError } from './errors'
import { isRequestCanceled } from './client'

/** 4xx·네트워크 끊김처럼 예상할 수 있는 실패는 기록하지 않는다 (FE 컨벤션 8절) */
function isExpected(error: Error) {
  return (
    isRequestCanceled(error) ||
    (error instanceof ApiError && error.status < 500) ||
    error instanceof NetworkError
  )
}

export function createQueryClient() {
  return new QueryClient({
    queryCache: new QueryCache({
      onError: (error) => {
        if (!isExpected(error)) console.error(error)
      },
    }),
    defaultOptions: {
      queries: {
        // 4xx는 다시 요청하지 않고, 5xx와 네트워크 오류만 1회 다시 요청한다 (FE 컨벤션 6·7절)
        retry: (failureCount, error) => {
          if (isRequestCanceled(error)) return false
          if (error instanceof ApiError && error.status < 500) return false
          return failureCount < 1
        },
      },
    },
  })
}
