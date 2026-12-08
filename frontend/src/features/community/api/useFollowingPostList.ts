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
  })
}
