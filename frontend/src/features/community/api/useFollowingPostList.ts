import { useQuery } from '@tanstack/vue-query'
import { computed, type Ref } from 'vue'
import { communityKeys } from './communityKeys'
import { fetchFollowingPosts, POST_LIST_SIZE } from './communityApi'

/** 커뮤니티 팔로잉 탭 글 목록 (MVP-C20). 회원이 팔로잉 탭을 볼 때만 요청한다 */
export function useFollowingPostList(apiPage: Ref<number>, enabled: Ref<boolean>) {
  return useQuery({
    queryKey: computed(() => communityKeys.following(apiPage.value, POST_LIST_SIZE)),
    queryFn: () => fetchFollowingPosts(apiPage.value, POST_LIST_SIZE),
    enabled,
    // 다른 화면에서 팔로우를 바꾸고 돌아왔을 때 예전 목록을 먼저 그리지 않게 화면을 떠나면 캐시를 버린다 (MVP-C20)
    gcTime: 0,
  })
}
