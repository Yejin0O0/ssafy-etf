import { QueryCache, QueryClient } from '@tanstack/vue-query'
import { watch } from 'vue'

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

/**
 * 인증 세대가 바뀌면 이전 인증의 조회 결과를 지우고, 화면이 관찰 중인 조회는 새 인증으로 다시 불러온다.
 * 돌려준 함수로 감시를 멈춘다.
 */
export function syncQueriesWithAuth(queryClient: QueryClient, getGeneration: () => number) {
  const queryCache = queryClient.getQueryCache()
  // 세대가 바뀐 즉시 비운다. 진행 중인 요청은 취소되어 늦게 끝나도 반영되지 않는다.
  const stopClear = watch(
    getGeneration,
    () => {
      for (const query of queryCache.getAll()) {
        if (query.getObserversCount() > 0) query.reset()
        else queryCache.remove(query)
      }
      queryClient.getMutationCache().clear()
    },
    { flush: 'sync' },
  )
  // 세대는 Access 토큰보다 먼저 바뀌고, 키에 세대가 든 조회는 Vue 갱신에서 새 키로 옮겨 간다.
  // 그래서 같은 변경의 갱신이 끝난 뒤 켜져 있는 조회만 다시 부른다.
  const stopRefetch = watch(
    getGeneration,
    () => void queryClient.refetchQueries({ type: 'active' }),
    {
      flush: 'post',
    },
  )
  return () => {
    stopClear()
    stopRefetch()
  }
}
