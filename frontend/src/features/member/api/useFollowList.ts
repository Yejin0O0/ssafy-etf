import { useQuery } from '@tanstack/vue-query'
import { computed, type Ref } from 'vue'
import { FOLLOW_LIST_SIZE, fetchFollowList, fetchMember, type FollowListKind } from './memberApi'

/** 팔로워·팔로잉 목록 화면 (MVP-C19). 상단 닉네임과 없는 회원 판단은 회원 조회로 한다. */
export function useFollowList(memberId: Ref<number>, kind: Ref<FollowListKind>, page: Ref<number>) {
  const validId = computed(() => Number.isSafeInteger(memberId.value) && memberId.value > 0)
  const member = useQuery({
    queryKey: computed(() => ['member', memberId.value, 'summary']),
    queryFn: () => fetchMember(memberId.value),
    enabled: validId,
  })
  const list = useQuery({
    // 크기가 바뀌면 다른 캐시로 보도록 size도 키에 넣는다(게시글 목록과 같다)
    queryKey: computed(() => ['member', memberId.value, kind.value, page.value, FOLLOW_LIST_SIZE]),
    queryFn: () => fetchFollowList(memberId.value, kind.value, page.value),
    // 회원을 확인한 뒤에 목록을 요청한다. 없거나 탈퇴한 회원에게 목록 요청을 보내지 않는다
    enabled: computed(() => validId.value && member.isSuccess.value),
  })
  return { member, list, validId }
}
