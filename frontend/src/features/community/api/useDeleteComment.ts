import { useMutation, useQueryClient, type QueryFilters } from '@tanstack/vue-query'
import { useAuthStore } from '@/features/auth'
import { ApiError, createAuthCanceledError } from '@/shared/api'
import { communityKeys } from './communityKeys'
import { deleteComment, type CommentItem, type CommentListResponse } from './communityApi'

export interface DeleteCommentInput {
  postId: number
  commentId: number
}

/**
 * 댓글 삭제 (MVP-C09). 지우면 그 글의 댓글 목록에서 바로 빼서 댓글 수가 줄고, 댓글 수가 담긴 글 목록·상세는 무효로 둔다.
 * 회원 페이지 글 목록은 들어올 때 다시 읽는다(staleTime 0). 다른 도메인 키는 여기서 만들지 않는다(useUpdatePost와 같다).
 * 없거나 이미 지운 댓글(COMMENT_NOT_FOUND)이면 댓글 목록을 다시 불러오게 하고,
 * 글이 없거나 삭제됐으면(POST_NOT_FOUND, MVP-C05~C09 공통) 그 글이 남은 캐시를 지운다.
 * 요청 중 로그인 세대가 바뀌면 결과를 캐시에 반영하지 않고 다시 조회하게만 한 뒤 취소 오류로 끝낸다
 * (FE 컨벤션 '인증 상태 변경 중 요청')
 */
export function useDeleteComment() {
  const auth = useAuthStore()
  const queries = useQueryClient()

  function invalidateCommentCounts(postId: number) {
    void queries.invalidateQueries({ queryKey: communityKeys.lists() })
    void queries.invalidateQueries({ queryKey: communityKeys.detail(postId), exact: true })
  }

  async function removeDeletedComment({ postId, commentId }: DeleteCommentInput) {
    // 삭제 전에 시작된 댓글 조회가 늦게 끝나 지운 댓글을 되살리지 않게 먼저 멈춘다
    await queries.cancelQueries({ queryKey: communityKeys.comments(postId), exact: true })
    queries.setQueryData<CommentListResponse>(communityKeys.comments(postId), (old) =>
      old ? { ...old, items: old.items.filter((comment) => comment.id !== commentId) } : old,
    )
    // 작성 뒤 확인된 댓글(useCreateComment)에 남아 있으면 목록에 다시 합쳐지므로 함께 뺀다
    queries.setQueryData<CommentItem[]>(communityKeys.confirmedComments(postId), (old) =>
      old?.filter((comment) => comment.id !== commentId),
    )
    // 첫 목록 조회 중이었으면 위에서 멈춘 조회를 다시 시작한다. 전체 목록을 받기 전이라 빈 목록을 넣지 않는다
    if (queries.getQueryData(communityKeys.comments(postId)) === undefined) {
      void queries.invalidateQueries({ queryKey: communityKeys.comments(postId), exact: true })
    }
    invalidateCommentCounts(postId)
  }

  function removeDeletedPost(postId: number) {
    queries.removeQueries({ queryKey: communityKeys.lists() })
    queries.removeQueries({ queryKey: communityKeys.detail(postId) })
  }

  // 앞 세대 응답의 내용은 쓰지 않고, 지금 세션의 조회로 다시 확인하게만 한다
  async function revalidateAfterSessionChange(postId: number) {
    const affected: QueryFilters[] = [
      { queryKey: communityKeys.lists() },
      { queryKey: communityKeys.detail(postId) },
    ]
    // 데이터가 없는 첫 조회는 무효화만 하면 재사용되므로 먼저 취소한다
    await Promise.all(affected.map((filter) => queries.cancelQueries(filter)))
    for (const filter of affected) void queries.invalidateQueries(filter)
  }

  return useMutation({
    // 오프라인이면 멈춰 있다가 계정이 바뀐 뒤 보내지 않도록 바로 보내고, 실패는 실패로 보인다
    networkMode: 'always',
    mutationFn: async (input: DeleteCommentInput) => {
      const generation = auth.generation
      try {
        await deleteComment(input.postId, input.commentId)
      } catch (cause) {
        if (generation !== auth.generation) {
          await revalidateAfterSessionChange(input.postId)
          throw createAuthCanceledError()
        }
        if (cause instanceof ApiError && cause.code === 'POST_NOT_FOUND') {
          removeDeletedPost(input.postId)
        } else if (cause instanceof ApiError && cause.code === 'COMMENT_NOT_FOUND') {
          // 다른 탭 등에서 이미 지워졌다. 작성 뒤 확인된 댓글에만 있어도 되살아나지 않게 두 캐시에서 빼고 목록을 다시 읽는다
          await removeDeletedComment(input)
          void queries.invalidateQueries({ queryKey: communityKeys.comments(input.postId) })
        }
        throw cause
      }
      if (generation !== auth.generation) {
        await revalidateAfterSessionChange(input.postId)
        throw createAuthCanceledError()
      }
      await removeDeletedComment(input)
    },
    retry: false,
  })
}
