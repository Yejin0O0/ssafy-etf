import { notifyManager, useQuery, useQueryClient } from '@tanstack/vue-query'
import { computed, type MaybeRef, toValue } from 'vue'
import { communityKeys } from './communityKeys'
import { fetchComments, type CommentItem } from './communityApi'

/**
 * 글의 댓글 전체. 페이지 없이 오래된 순으로 받는다(MVP-C06).
 * 조회를 시작할 때 이미 확인된 댓글(useCreateComment)은 받은 전체 목록이 기준이라 확인 캐시에서 정리한다.
 * 다른 탭에서 지운 댓글이 확인 캐시로 다시 합쳐져 남지 않게 한다. 조회 중에 새로 확인된 댓글과 취소된 조회는 건드리지 않는다
 */
export function useCommentList(postId: MaybeRef<number>) {
  const queryClient = useQueryClient()

  return useQuery({
    queryKey: computed(() => communityKeys.comments(toValue(postId))),
    queryFn: async ({ signal }) => {
      const id = toValue(postId)
      const confirmedKey = communityKeys.confirmedComments(id)
      const before = new Set(
        (queryClient.getQueryData<CommentItem[]>(confirmedKey) ?? []).map((comment) => comment.id),
      )
      const response = await fetchComments(id)
      // 취소된 조회(댓글 삭제가 멈춘 조회 등)의 늦은 응답은 결과로 쓰이지 않으므로 확인 캐시도 건드리지 않는다
      if (before.size > 0 && !signal.aborted) {
        // 받은 목록을 먼저 넣고 같은 알림 묶음에서 확인 캐시를 정리한다. 정리가 먼저 화면에 닿으면
        // 확인된 댓글이 잠깐 사라져 그 댓글을 고치던 입력창이 닫힌다
        notifyManager.batch(() => {
          queryClient.setQueryData(communityKeys.comments(id), response)
          queryClient.setQueryData<CommentItem[]>(confirmedKey, (old) =>
            old?.filter((comment) => !before.has(comment.id)),
          )
        })
      }
      return response
    },
    enabled: computed(() => !isNaN(toValue(postId))),
  })
}
