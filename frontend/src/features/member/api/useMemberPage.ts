import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch, type Ref } from 'vue'
import { useAuthStore } from '@/features/auth'
import { changeFollow, fetchMember, fetchMemberPosts, type MemberPageResponse } from './memberApi'

// 로그인 세대가 바뀌면 캐시를 분리한다. 같은 세대의 토큰 재발급은 상태를 유지한다.
let sessionSequence = 0

export function useMemberPage(memberId: Ref<number>, page: Ref<number>) {
  const auth = useAuthStore()
  const client = useQueryClient()
  const session = ref(++sessionSequence)
  const infoKey = (id: number, scope: number) => ['member', id, 'info', scope] as const
  watch(
    () => auth.generation,
    () => {
      session.value = ++sessionSequence
    },
  )
  const validId = computed(() => Number.isSafeInteger(memberId.value) && memberId.value > 0)
  const member = useQuery({
    queryKey: computed(() => infoKey(memberId.value, session.value)),
    queryFn: () => fetchMember(memberId.value),
    enabled: validId,
    gcTime: 0,
  })
  const posts = useQuery({
    queryKey: computed(() => ['member', memberId.value, 'posts', page.value]),
    queryFn: () => fetchMemberPosts(memberId.value, page.value),
    enabled: computed(() => validId.value && !!member.data.value),
  })
  const follow = useMutation({
    // 오프라인이면 멈춰 있다가 계정이 바뀐 뒤 보내지 않도록 바로 보내고, 실패는 실패로 보인다.
    networkMode: 'always',
    onMutate: (input) =>
      client.cancelQueries({ queryKey: infoKey(input.memberId, input.session), exact: true }),
    mutationFn: (input: { memberId: number; following: boolean; session: number }) =>
      changeFollow(input.memberId, input.following),
    onSuccess: async (result, input) => {
      // 요청 중에 시작된 재조회가 변경 전 상태로 늦게 도착해 성공 응답을 덮지 않게 한다.
      await client.cancelQueries({ queryKey: infoKey(input.memberId, input.session), exact: true })
      client.setQueryData<MemberPageResponse>(infoKey(input.memberId, input.session), (old) =>
        old ? { ...old, ...result } : old,
      )
    },
  })
  watch([memberId, session], () => follow.reset())
  function toggleFollow() {
    const data = member.data.value
    if (!auth.isLoggedIn || !data || data.following === null || follow.isPending.value) return
    follow.mutate({ memberId: memberId.value, following: !data.following, session: session.value })
  }
  return { member, posts, follow, toggleFollow, validId }
}
