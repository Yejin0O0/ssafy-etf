import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, watch, type Ref } from 'vue'
import { communityKeys } from './communityKeys'
import { fetchFollowingPosts, POST_LIST_SIZE } from './communityApi'

/** 커뮤니티 팔로잉 탭 글 목록 (MVP-C20). 회원이 팔로잉 탭을 볼 때만 요청한다 */
export function useFollowingPostList(apiPage: Ref<number>, enabled: Ref<boolean>) {
  const client = useQueryClient()
  // 다른 화면에서 팔로우를 바꾸고 돌아왔을 때 예전 목록을 먼저 그리지 않게, 팔로잉 탭을 떠나면 캐시를 버린다.
  // 같은 화면에서 '전체' 탭으로 바꾸면 observer가 남아 gcTime만으로는 지워지지 않으므로 직접 지운다.
  watch(enabled, (on) => {
    if (!on) client.removeQueries({ queryKey: [...communityKeys.lists(), 'following'] })
  })
  return useQuery({
    queryKey: computed(() => communityKeys.following(apiPage.value, POST_LIST_SIZE)),
    queryFn: () => fetchFollowingPosts(apiPage.value, POST_LIST_SIZE),
    enabled,
    gcTime: 0,
  })
}
