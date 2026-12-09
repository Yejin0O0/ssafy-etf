import { useQuery } from '@tanstack/vue-query'
import { computed, type MaybeRef, toValue } from 'vue'
import { communityKeys } from './communityKeys'
import { fetchComments } from './communityApi'

/** 글의 댓글 전체. 페이지 없이 오래된 순으로 받는다(MVP-C06) */
export function useCommentList(postId: MaybeRef<number>) {
  return useQuery({
    queryKey: computed(() => communityKeys.comments(toValue(postId))),
    queryFn: () => fetchComments(toValue(postId)),
    enabled: computed(() => !isNaN(toValue(postId))),
  })
}
