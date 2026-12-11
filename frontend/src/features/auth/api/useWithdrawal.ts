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
      // 로그아웃(useLogout)의 이 탭 정리와 같다. 서버 로그인 묶음은 이미 없으므로 서버 로그아웃은 부르지 않는다
      const endSession = async () => {
        auth.logout()
        await queries.cancelQueries()
        queries.clear()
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
          await endSession()
        })
      try {
        await remove()
      } catch (cause) {
        assertCurrent()
        if (!(cause instanceof ApiError) || cause.code !== 'AUTH_TOKEN_EXPIRED') throw cause
        // 같은 잠금을 다시 잡아야 하는 재발급은 탈퇴 잠금을 놓은 뒤 한 번만 수행한다.
        // 전제: refresh()는 같은 계정의 Access만 바꾸고 generation을 올리지 않는다.
        // refresh가 generation을 바꾸게 되면 아래 재시도의 assertCurrent()가 탈퇴를 조용히 취소한다.
        try {
          await auth.refresh()
        } catch (refreshError) {
          assertCurrent()
          // 재발급할 수 없는 로그인이다. 자동 재발급 실패처럼 Access가 남아 같은 실패를 반복하지 않게 로그아웃한다
          if (refreshError instanceof ApiError && refreshError.code === 'AUTH_REFRESH_INVALID')
            await endSession()
          throw refreshError
        }
        await remove()
      }
    },
    retry: false,
  })
}
