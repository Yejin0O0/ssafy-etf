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

export const myInfoKey = (generation: number) => ['my-info', generation]

/** 재발급할 수 없게 끝난 로그인이다(인증 설계 오류 코드 표의 '로그아웃'). 다시 로그인해야 한다 */
const isRefreshEnded = (error: unknown) =>
  error instanceof ApiError &&
  (error.code === 'AUTH_REFRESH_INVALID' || error.code === 'AUTH_REFRESH_REUSED')

async function fetchMyInfo(signal?: AbortSignal, skipAuthRefresh = false) {
  const { data } = await http.get<components['schemas']['MyInfoResponse']>(
    apiPath('get', '/api/v1/members/me'),
    { signal, skipAuthRefresh },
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

/**
 * 회원 탈퇴 (MVP-A06). 이메일 회원은 비밀번호를, 카카오 회원은 본문 없이 보낸다. 탈퇴는 확인창을 연 계정에만 적용한다.
 * 그사이 로그인이 바뀌어 탈퇴 요청을 보내지 않고 끝나면 onSessionChanged로 알린다 (#132).
 * 캐시는 세대 감시(syncQueriesWithAuth)가 정리한다.
 */
export function useWithdrawal(onWithdrawn: () => void, onSessionChanged: () => void) {
  const auth = useAuthStore()
  const queries = useQueryClient()
  return useMutation({
    // 카카오 계정은 본문 없이 보낸다
    mutationFn: async (request?: components['schemas']['WithdrawalRequest']) => {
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
      // 탈퇴 요청이 성공했거나 결과를 모르면 true. 그 뒤의 취소는 탈퇴하지 않았다고 안내하지 않는다
      let mayHaveWithdrawn = false
      // 탈퇴가 확인됐을 때만 쓴다. 서버 로그인 묶음은 이미 없으므로 서버 로그아웃은 부르지 않는다
      const finishWithdrawal = () => {
        onWithdrawn()
        auth.logout()
      }
      // 로그인이 끝났지만 탈퇴됐는지는 모른다. 자동 인증 실패처럼 이 탭의 로그인만 정리하고
      // 다른 탭의 로그인 복원은 막지 않는다. 세대가 이미 올라갔으면(공통 인증 처리) 다시 올리지 않는다
      const endLocalSession = () => {
        if (generation === auth.generation) auth.clearAfterAuthFailure()
      }
      const remove = () =>
        withAuthSessionLock(async () => {
          assertCurrent()
          try {
            await http.delete(apiPath('delete', '/api/v1/members/me'), {
              ...(request ? { data: request } : {}),
              skipAuthRefresh: true,
              onStaleAuthResponse: () => {
                mayHaveWithdrawn = true
              },
            })
          } catch (cause) {
            if (cause instanceof NetworkError) mayHaveWithdrawn = true
            // 다른 탭의 탈퇴가 먼저 끝나 회원이 이미 없다. 이 계정은 탈퇴됐다
            if (cause instanceof ApiError && cause.code === 'MEMBER_NOT_FOUND') {
              mayHaveWithdrawn = true
              assertCurrent()
              finishWithdrawal()
              return
            }
            throw cause
          }
          mayHaveWithdrawn = true
          assertCurrent()
          finishWithdrawal()
        })
      /**
       * 자동 재발급을 거치지 않고 내 정보를 조회한다. Access가 만료됐으면 직접 한 번 재발급한다.
       * 공통 자동 재발급은 일시적인 재발급 실패에도 이 탭을 로그아웃하므로 쓰지 않는다
       */
      const fetchMyInfoKeepingSession = async () => {
        try {
          return await fetchMyInfo(undefined, true)
        } catch (cause) {
          if (!(cause instanceof ApiError) || cause.code !== 'AUTH_TOKEN_EXPIRED') throw cause
        }
        await auth.refresh()
        // 같은 회원의 재발급은 세대를 바꾸지 않는다. 바뀌었으면 다른 로그인이나 다른 회원이다
        assertCurrent()
        return fetchMyInfo(undefined, true)
      }
      /** 응답을 받지 못해 결과를 모르면 내 정보를 다시 조회해 탈퇴됐는지 확인한다. 탈퇴됐으면 true */
      const confirmWithdrawn = async (): Promise<boolean> => {
        assertCurrent()
        let data: components['schemas']['MyInfoResponse'] | undefined
        let failure: unknown
        try {
          // 재발급이 잠금을 잡으므로 탈퇴 잠금 밖에서 조회한다
          data = await fetchMyInfoKeepingSession()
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
        // 회원이 없다는 응답만 탈퇴의 근거로 본다
        if (failure.code === 'MEMBER_NOT_FOUND') {
          finishWithdrawal()
          return true
        }
        // AUTH_TOKEN_INVALID는 다른 기기의 비밀번호 재설정 등으로 로그인 묶음만 끝나도 온다.
        // AUTH_REFRESH_INVALID·AUTH_REFRESH_REUSED는 재발급할 수 없는 로그인이다. 모두 탈퇴 완료로 보지 않고 다시 로그인하게 한다
        if (failure.code === 'AUTH_TOKEN_INVALID' || isRefreshEnded(failure)) {
          endLocalSession()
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
      const removeRetryingOnce = async () => {
        try {
          await removeOrConfirm()
        } catch (cause) {
          assertCurrent()
          if (!(cause instanceof ApiError) || cause.code !== 'AUTH_TOKEN_EXPIRED') throw cause
          // 같은 잠금을 다시 잡아야 하는 재발급은 탈퇴 잠금을 놓은 뒤 한 번만 수행한다.
          // 재발급은 탭끼리 공유하는 Refresh 쿠키를 따른다. 다른 탭의 로그인으로 다른 회원이 되면
          // refresh()가 세대를 올리므로(#58) 재시도의 assertCurrent()가 새 계정으로 탈퇴를 보내지 않는다
          try {
            await auth.refresh()
          } catch (refreshError) {
            assertCurrent()
            // 재발급할 수 없는 로그인이다. 자동 재발급 실패처럼 Access가 남아 같은 실패를 반복하지 않게 이 탭을 정리한다
            if (isRefreshEnded(refreshError)) endLocalSession()
            throw refreshError
          }
          await removeOrConfirm()
        }
      }
      try {
        await removeRetryingOnce()
      } catch (cause) {
        // 탈퇴 요청을 보내기 전에 로그인이 바뀌어 멈췄다. 확인한 계정은 탈퇴하지 않았다
        if (isRequestCanceled(cause) && !mayHaveWithdrawn) onSessionChanged()
        throw cause
      }
    },
    retry: false,
  })
}
