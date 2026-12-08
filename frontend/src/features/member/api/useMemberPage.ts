import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, ref, watch, type Ref } from 'vue'
import { useAuthStore } from '@/features/auth'
import { changeFollow, fetchMember, fetchMemberPosts, type MemberPageResponse } from './memberApi'

// �α��� ���밡 �ٲ�� ĳ�ø� �и��Ѵ�. ���� ������ ��ū ��߱��� ���¸� �����Ѵ�.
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
    onMutate: (input) =>
      client.cancelQueries({ queryKey: infoKey(input.memberId, input.session), exact: true }),
    mutationFn: (input: { memberId: number; following: boolean; session: number }) =>
      changeFollow(input.memberId, input.following),
    onSuccess: (result, input) => {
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
