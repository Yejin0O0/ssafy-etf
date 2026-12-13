import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { ApiError } from '@/shared/api'
import { createComment, type CommentCreateRequest } from './communityApi'
import { communityKeys } from './communityKeys'

/**
 * 댓글 작성 (MVP-C07). 다시 요청하지 않는다: 응답만 유실됐을 때 다시 보내면 댓글이 중복될 수 있어 사용자가 직접 누른다.
 * 성공하면 그 글의 댓글 목록(상세의 댓글 수)·상세와 커뮤니티 목록의 댓글 수를 새로 읽게 한다.
 * 회원 페이지 글 목록은 들어올 때 다시 읽는다(staleTime 0).
 */
export function useCreateComment() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ postId, body }: { postId: number; body: CommentCreateRequest }) =>
      createComment(postId, body),
    retry: false,
    onSuccess: (_, { postId }) =>
      Promise.all([
        queryClient.invalidateQueries({ queryKey: communityKeys.comments(postId) }),
        queryClient.invalidateQueries({ queryKey: communityKeys.detail(postId), exact: true }),
        queryClient.invalidateQueries({ queryKey: communityKeys.lists() }),
      ]),
    // 그사이 삭제된 글이면 뒤로 가기로 남은 캐시가 보이지 않게 지운다
    onError: (error, { postId }) => {
      if (error instanceof ApiError && error.code === 'POST_NOT_FOUND') {
        queryClient.removeQueries({ queryKey: communityKeys.detail(postId) })
        return queryClient.invalidateQueries({ queryKey: communityKeys.lists() })
      }
    },
  })
}
