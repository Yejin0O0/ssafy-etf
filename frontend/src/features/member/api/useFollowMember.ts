import {
  hashKey,
  useMutation,
  useQueryClient,
  type Query,
  type QueryFilters,
  type QueryKey,
} from '@tanstack/vue-query'
import { watch } from 'vue'
import { useAuthStore } from '@/features/auth'
import { communityKeys } from '@/features/community'
import { changeFollow } from './memberApi'

type FollowResult = Awaited<ReturnType<typeof changeFollow>>
type FollowInput = {
  memberId: number
  following: boolean
  key: QueryKey
  generation: number
  sequence: number
}

// 대상 회원마다 마지막으로 보낸 팔로우 요청. 같은 회원을 보여 주는 다른 화면(같은 작성자의 다른 글, 회원 페이지)이나
// 화면을 떠났다 돌아와 다시 눌러도 순서를 이어 보도록 모듈에 둔다. 계정이 바뀐 응답은 세대 검사로 따로 버린다.
const latestRequest = new Map<number, number>()
let requestSequence = 0

/** 이 회원의 팔로우 상태를 보여 주는 화면의 조회: 회원 페이지 정보와 그 회원이 쓴 글의 상세 */
function showsMember(query: Query, memberId: number) {
  const [scope, id, part] = query.queryKey
  if (scope === 'member') return id === memberId && part === 'info'
  // 글 상세만 본다. 댓글 등 상세 아래 조회는 작성자 팔로우와 관계없다
  const details = communityKeys.details()
  const isDetail =
    query.queryKey.length === details.length + 1 &&
    details.every((segment, index) => query.queryKey[index] === segment)
  if (isDetail) {
    // 아직 응답이 오지 않은 첫 조회는 누구의 글인지 모르고 팔로우 전 상태를 읽었을 수 있어 다시 읽는다.
    if (query.state.data === undefined) return true
    return (
      (query.state.data as { authorMemberId?: number | null } | undefined)?.authorMemberId ===
      memberId
    )
  }
  return false
}

/**
 * 팔로우·언팔로우 (MVP-C18). 회원 페이지와 글 상세의 팔로우 버튼이 같이 쓴다.
 * 응답을 받은 뒤에만 버튼이 보여 주는 조회에 서버의 상태를 반영한다.
 *
 * @param target.queryKey 버튼이 보여 주는 팔로우 상태가 담긴 조회의 키. 요청을 보낼 때 읽은 키에 결과를 쓴다
 * @param target.apply 그 조회 데이터에 응답을 반영한 새 데이터
 */
export function useFollowMember<T>(target: {
  queryKey: (memberId: number) => QueryKey
  apply: (old: T, result: FollowResult) => T
}) {
  const auth = useAuthStore()
  const client = useQueryClient()
  const follow = useMutation({
    // 오프라인이면 멈춰 있다가 계정이 바뀐 뒤 보내지 않도록 바로 보내고, 실패는 실패로 보인다.
    networkMode: 'always',
    onMutate: (input: FollowInput) => client.cancelQueries({ queryKey: input.key, exact: true }),
    mutationFn: (input: FollowInput) => changeFollow(input.memberId, input.following),
    onSuccess: async (result, input) => {
      // 그사이 다른 계정이 됐으면 새 계정의 화면에 앞 계정의 결과를 섞지 않는다.
      if (input.generation !== auth.generation) return
      const own = hashKey(input.key)
      // 같은 회원에게 뒤에 보낸 요청이 있으면 이 응답이 그 결과를 덮지 않게 한다.
      // 서버가 처리한 순서는 모르므로 그 회원을 보여 주는 화면을 모두 다시 읽는다.
      const isLatest = latestRequest.get(input.memberId) === input.sequence
      if (isLatest) {
        // 요청 중에 시작된 재조회가 변경 전 상태로 늦게 도착해 성공 응답을 덮지 않게 한다.
        await client.cancelQueries({ queryKey: input.key, exact: true })
        client.setQueryData<T>(input.key, (old) => (old ? target.apply(old, result) : old))
      }
      // 같은 회원을 보여 주는 다른 화면은 다음에 볼 때 서버에서 다시 읽는다.
      // 데이터가 없는 첫 조회는 무효화만 하면 진행 중인 요청을 재사용하므로 먼저 취소한다.
      const affected: QueryFilters = {
        predicate: (query) =>
          (!isLatest || query.queryHash !== own) && showsMember(query, input.memberId),
      }
      await client.cancelQueries(affected)
      void client.invalidateQueries(affected)
    },
    onSettled: (_result, _error, input) => {
      if (latestRequest.get(input.memberId) === input.sequence) latestRequest.delete(input.memberId)
    },
  })
  watch(
    () => auth.generation,
    () => follow.reset(),
  )
  /** following은 지금 버튼이 보여 주는 상태다. 반대 상태로 바꾸기를 요청한다 */
  function toggleFollow(memberId: number, following: boolean) {
    if (!auth.isLoggedIn || follow.isPending.value) return
    const key = target.queryKey(memberId)
    const sequence = ++requestSequence
    latestRequest.set(memberId, sequence)
    follow.mutate({ memberId, following: !following, key, generation: auth.generation, sequence })
  }
  return { follow, toggleFollow }
}
