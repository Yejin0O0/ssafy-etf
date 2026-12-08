import { useQuery } from '@tanstack/vue-query'
import { computed, type Ref } from 'vue'
import { fetchFollowList, fetchMember, type FollowListKind } from './memberApi'

/** 팔로워·팔로잉 목록 화면 (MVP-C19). 상단 닉네임과 없는 회원 판단은 회원 조회로 한다. */
export function useFollowList(memberId: Ref<number>, kind: Ref<FollowListKind>, page: Ref<number>) {
  const validId = computed(() => Number.isSafeInteger(memberId.value) && memberId.value > 0)
  const member = useQuery({
    queryKey: computed(() => ['member', memberId.value, 'summary']),
    queryFn: () => fetchMember(memberId.value),
    enabled: validId,
  })
  const list = useQuery({
    queryKey: computed(() => ['member', memberId.value, kind.value, page.value]),
    queryFn: () => fetchFollowList(memberId.value, kind.value, page.value),
    enabled: validId,
  })
  return { member, list, validId }
}
