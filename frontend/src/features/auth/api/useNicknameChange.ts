import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { apiPath, http } from '@/shared/api'
import type { components } from '@/shared/api/schema'
import { useAuthStore } from '../stores/useAuthStore'
import { myInfoKey } from './useWithdrawal'

type MyInfoResponse = components['schemas']['MyInfoResponse']

/**
 * 닉네임 변경 (MVP-A11). 바뀐 내 정보로 캐시를 바꾸고, 닉네임을 보여주는 다른 조회(글·댓글·회원 페이지·팔로우 목록)는
 * 다시 불러오게 한다
 */
export function useNicknameChange() {
  const auth = useAuthStore()
  const queries = useQueryClient()
  return useMutation({
    mutationFn: async (nickname: string) => {
      const request: components['schemas']['NicknameChangeRequest'] = { nickname }
      const { data } = await http.patch<MyInfoResponse>(
        apiPath('patch', '/api/v1/members/me'),
        request,
      )
      return data
    },
    onSuccess: (data) => {
      const key = myInfoKey(auth.generation)
      queries.setQueryData(key, data)
      void queries.invalidateQueries({ predicate: (query) => query.queryKey[0] !== key[0] })
    },
    retry: false,
  })
}
