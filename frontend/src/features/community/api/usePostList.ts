import { useQuery } from '@tanstack/vue-query'
import { computed, type Ref } from 'vue'
import { communityKeys } from './communityKeys'
import { fetchPosts, POST_LIST_SIZE } from './communityApi'

export function usePostList(apiPage: Ref<number>) {
  return useQuery({
    queryKey: computed(() => communityKeys.list(apiPage.value, POST_LIST_SIZE)),
    queryFn: () => fetchPosts(apiPage.value, POST_LIST_SIZE),
  })
}
