import { computed } from 'vue'
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { ApiError, apiPath, createAuthCanceledError, http } from '@/shared/api'
import type { components } from '@/shared/api/schema'
import { useAuthStore } from '../stores/useAuthStore'
import { withAuthSessionLock } from './authSession'

export function useMyInfo() {
  const auth = useAuthStore()
  return useQuery({
    queryKey: computed(() => ['my-info', auth.generation]),
    enabled: computed(() => auth.isLoggedIn),
    queryFn: async ({ signal }) => {
      const { data } = await http.get<components['schemas']['MyInfoResponse']>(
        apiPath('get', '/api/v1/members/me'),
        { signal },
      )
      return data
    },
  })
}

export function useWithdrawal(onWithdrawn: () => void) {
  const auth = useAuthStore()
  const queries = useQueryClient()
  return useMutation({
    mutationFn: async (request: components['schemas']['WithdrawalRequest']) => {
      const generation = auth.generation
      const assertCurrent = () => {
        if (generation !== auth.generation) throw createAuthCanceledError()
      }
      const remove = () =>
        withAuthSessionLock(async () => {
          assertCurrent()
          await http.delete(apiPath('delete', '/api/v1/members/me'), {
            data: request,
            skipAuthRefresh: true,
          })
          assertCurrent()
          onWithdrawn()
          auth.logout()
          await queries.cancelQueries()
          queries.clear()
        })
      try {
        await remove()
      } catch (cause) {
        assertCurrent()
        if (!(cause instanceof ApiError) || cause.code !== 'AUTH_TOKEN_EXPIRED') throw cause
        // 같은 잠금을 다시 잡아야 하는 재발급은 탈퇴 잠금을 놓은 뒤 한 번만 수행한다.
        // 전제: refresh()는 같은 계정의 Access만 바꾸고 generation을 올리지 않는다.
        // refresh가 generation을 바꾸게 되면 아래 재시도의 assertCurrent()가 탈퇴를 조용히 취소한다.
        await auth.refresh()
        await remove()
      }
    },
    retry: false,
  })
}
