import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRef, toValue } from 'vue'
import type { CommentItem } from './communityApi'
import { communityKeys } from './communityKeys'

/** 전체 목록을 받기 전에 등록이 확인된 댓글을 관찰한다. */
export function useConfirmedComments(postId: MaybeRef<number>) {
  const queryClient = useQueryClient()
  const queryKey = computed(() => communityKeys.confirmedComments(toValue(postId)))

  return useQuery({
    queryKey,
    queryFn: () => Promise.resolve(queryClient.getQueryData<CommentItem[]>(queryKey.value) ?? []),
    enabled: false,
    initialData: [] as CommentItem[],
  })
}
