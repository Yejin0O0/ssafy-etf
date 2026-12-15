import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { apiPath, http } from '@/shared/api'
import type { components } from '@/shared/api/schema'
import { myInfoKey } from './useWithdrawal'

type MyInfoResponse = components['schemas']['MyInfoResponse']

/**
 * 닉네임 변경 (MVP-A11). generation은 편집을 시작한 회원의 인증 세대다. 그사이 다른 계정으로 바뀌었으면
 * 보내지 않고(MemberAuthLostError), 보낸 뒤 바뀌었으면 응답을 버린다(공통 인증 처리의 CanceledError).
 * 성공하면 그 세대의 내 정보 캐시를 바꾸고, 닉네임을 보여주는 다른 조회(글·댓글·회원 페이지·팔로우 목록)는 다시 불러오게 한다
 */
export function useNicknameChange() {
  const queries = useQueryClient()
  return useMutation({
    mutationFn: async ({ nickname, generation }: { nickname: string; generation: number }) => {
      const request: components['schemas']['NicknameChangeRequest'] = { nickname }
      const { data } = await http.patch<MyInfoResponse>(
        apiPath('patch', '/api/v1/members/me'),
        request,
        { memberAuthGeneration: generation },
      )
      return data
    },
    onSuccess: async (data, { generation }) => {
      const key = myInfoKey(generation)
      // 저장 전에 시작한 내 정보 조회가 늦게 끝나 예전 닉네임으로 덮지 않게 먼저 취소한다
      await queries.cancelQueries({ queryKey: key, exact: true })
      queries.setQueryData(key, data)
      void queries.invalidateQueries({ predicate: (query) => query.queryKey[0] !== key[0] })
    },
    retry: false,
  })
}
