import { useQuery } from '@tanstack/vue-query'
import { communityKeys } from './communityKeys'
import { fetchPost } from './communityApi'

export function usePostDetail(postId: number) {
  return useQuery({
    queryKey: communityKeys.detail(postId),
    queryFn: () => fetchPost(postId),
  })
}
