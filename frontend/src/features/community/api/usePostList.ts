import { useQuery } from '@tanstack/vue-query'
import { computed, type Ref } from 'vue'
import { communityKeys } from './communityKeys'
import { fetchPosts } from './communityApi'

export function usePostList(apiPage: Ref<number>) {
  return useQuery({
    queryKey: computed(() => communityKeys.posts(apiPage.value)),
    queryFn: () => fetchPosts(apiPage.value),
  })
}
