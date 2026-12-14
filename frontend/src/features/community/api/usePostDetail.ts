import { useQuery } from '@tanstack/vue-query'
import { computed, type MaybeRef, toValue } from 'vue'
import { communityKeys } from './communityKeys'
import { fetchPost } from './communityApi'

/**
 * @param options.fresh 캐시가 있어도 들어올 때마다 다시 읽는다. 캐시의 isOwner는 다른 로그인 상태에서 읽었을 수 있어
 *   본인 확인이 필요한 화면(글 수정)은 다시 읽은 값으로 판단한다
 */
export function usePostDetail(postId: MaybeRef<number>, options: { fresh?: boolean } = {}) {
  return useQuery({
    queryKey: computed(() => communityKeys.detail(toValue(postId))),
    queryFn: () => fetchPost(toValue(postId)),
    enabled: computed(() => !isNaN(toValue(postId))),
    refetchOnMount: options.fresh ? 'always' : true,
  })
}
