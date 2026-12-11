import { computed } from 'vue'
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import {
  ApiError,
  apiPath,
  createAuthCanceledError,
  http,
  isRequestCanceled,
  NetworkError,
} from '@/shared/api'
import type { components } from '@/shared/api/schema'
import { useAuthStore } from '../stores/useAuthStore'
import { getAuthSessionRevision, withAuthSessionLock } from './authSession'

const myInfoKey = (generation: number) => ['my-info', generation]

async function fetchMyInfo(signal?: AbortSignal) {
  const { data } = await http.get<components['schemas']['MyInfoResponse']>(
    apiPath('get', '/api/v1/members/me'),
    { signal },
  )
  return data
}

export function useMyInfo() {
  const auth = useAuthStore()
  return useQuery({
    queryKey: computed(() => myInfoKey(auth.generation)),
    enabled: computed(() => auth.isLoggedIn),
    queryFn: ({ signal }) => fetchMyInfo(signal),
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
      // 다시 조회한 응답의 AUTH_TOKEN_INVALID는 공통 인증 처리가 세대를 먼저 올린다.
      // 그래서 결과 확인 뒤에는 세대 대신 로그인 자체가 바뀌었는지 본다(useLogout과 같은 방식)
      const localSessionVersion = auth.localSessionVersion
      const sessionRevision = auth.sessionRevision
      const sharedRevision = getAuthSessionRevision()
      const assertSameSession = () => {
        if (
          localSessionVersion !== auth.localSessionVersion ||
          sessionRevision !== auth.sessionRevision ||
          sharedRevision !== getAuthSessionRevision()
        )
          throw createAuthCanceledError()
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
      /** 응답을 받지 못해 결과를 모르면 내 정보를 다시 조회해 탈퇴됐는지 확인한다. 탈퇴됐으면 true */
      const confirmWithdrawn = async (): Promise<boolean> => {
        assertCurrent()
        let data: components['schemas']['MyInfoResponse'] | undefined
        let failure: unknown
        try {
          // 자동 재발급이 잠금을 잡으므로 탈퇴 잠금 밖에서 조회한다
          data = await fetchMyInfo()
        } catch (error) {
          failure = error
        }
        assertSameSession()
        if (data) {
          queries.setQueryData(myInfoKey(auth.generation), data)
          return false
        }
        if (isRequestCanceled(failure)) throw failure
        if (!(failure instanceof ApiError)) return false
        if (failure.code === 'AUTH_TOKEN_INVALID' || failure.code === 'MEMBER_NOT_FOUND') {
          onWithdrawn()
          await endSession()
          return true
        }
        // 조회 중 자동 재발급이 실패했다. 탈퇴 여부는 모르지만 로그인을 이어갈 수 없다
        if (failure.code === 'AUTH_REFRESH_INVALID') {
          await endSession()
          throw failure
        }
        return false
      }
      const removeOrConfirm = async () => {
        try {
          await remove()
        } catch (cause) {
          if (!(cause instanceof NetworkError)) throw cause
          if (!(await confirmWithdrawn())) throw cause
        }
      }
      try {
        await removeOrConfirm()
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
        await removeOrConfirm()
      }
    },
    retry: false,
  })
}
