import { useQuery } from '@tanstack/vue-query'
import { computed, type MaybeRef, toValue } from 'vue'
import { communityKeys } from './communityKeys'
import { fetchPost } from './communityApi'

export function usePostDetail(postId: MaybeRef<number>) {
  return useQuery({
    queryKey: computed(() => communityKeys.detail(toValue(postId))),
    queryFn: () => fetchPost(toValue(postId)),
    enabled: computed(() => !isNaN(toValue(postId))),
  })
}
