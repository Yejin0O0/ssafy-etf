import { useQuery } from '@tanstack/vue-query'
import { computed, ref, watch, type Ref } from 'vue'
import { useAuthStore } from '@/features/auth'
import { fetchMember, fetchMemberPosts, type MemberPageResponse } from './memberApi'
import { useFollowMember } from './useFollowMember'

// 로그인 세대가 바뀌면 캐시를 분리한다. 같은 세대의 토큰 재발급은 상태를 유지한다.
let sessionSequence = 0

export function useMemberPage(memberId: Ref<number>, page: Ref<number>) {
  const auth = useAuthStore()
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
  const { follow, toggleFollow: requestFollow } = useFollowMember<MemberPageResponse>({
    queryKey: (id) => infoKey(id, session.value),
    apply: (old, result) => ({ ...old, ...result }),
  })
  watch([memberId, session], () => follow.reset())
  function toggleFollow() {
    const data = member.data.value
    if (!data || data.following === null) return
    requestFollow(memberId.value, data.following)
  }
  return { member, posts, follow, toggleFollow, validId }
}
