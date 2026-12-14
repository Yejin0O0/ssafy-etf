import { useMutation, useQueryClient, type QueryFilters } from '@tanstack/vue-query'
import { useAuthStore } from '@/features/auth'
import { ApiError, createAuthCanceledError } from '@/shared/api'
import { communityKeys } from './communityKeys'
import { deleteComment, type CommentListResponse } from './communityApi'

export interface DeleteCommentInput {
  postId: number
  commentId: number
}

// 회원 페이지의 글 목록(useMemberPage: ['member', 회원 ID, 'posts', 페이지]). 행에 댓글 수가 있다
const memberPosts: QueryFilters = {
  predicate: ({ queryKey }) => queryKey[0] === 'member' && queryKey[2] === 'posts',
}

/**
 * 댓글 삭제 (MVP-C09). 지우면 그 글의 댓글 목록에서 바로 빼서 댓글 수가 줄고, 댓글 수가 담긴 글 목록은 무효로 둔다.
 * 없거나 이미 지운 댓글(COMMENT_NOT_FOUND)이면 댓글 목록을 다시 불러오게 하고,
 * 글이 없거나 삭제됐으면(POST_NOT_FOUND, MVP-C05~C09 공통) 그 글이 남은 캐시를 지운다.
 * 요청 중 로그인 세대가 바뀌면 결과를 캐시에 반영하지 않고 다시 조회하게만 한 뒤 취소 오류로 끝낸다
 * (FE 컨벤션 '인증 상태 변경 중 요청')
 */
export function useDeleteComment() {
  const auth = useAuthStore()
  const queries = useQueryClient()

  function invalidatePostLists() {
    void queries.invalidateQueries({ queryKey: communityKeys.lists() })
    void queries.invalidateQueries(memberPosts)
  }

  function removeDeletedComment({ postId, commentId }: DeleteCommentInput) {
    queries.setQueryData<CommentListResponse>(communityKeys.comments(postId), (old) =>
      old ? { ...old, items: old.items.filter((comment) => comment.id !== commentId) } : old,
    )
    invalidatePostLists()
  }

  function removeDeletedPost(postId: number) {
    queries.removeQueries({ queryKey: communityKeys.lists() })
    queries.removeQueries(memberPosts)
    queries.removeQueries({ queryKey: communityKeys.detail(postId) })
  }

  // 앞 세대 응답의 내용은 쓰지 않고, 지금 세션의 조회로 다시 확인하게만 한다
  async function revalidateAfterSessionChange(postId: number) {
    const affected: QueryFilters[] = [
      { queryKey: communityKeys.lists() },
      memberPosts,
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
          void queries.invalidateQueries({ queryKey: communityKeys.comments(input.postId) })
          invalidatePostLists()
        }
        throw cause
      }
      if (generation !== auth.generation) {
        await revalidateAfterSessionChange(input.postId)
        throw createAuthCanceledError()
      }
      removeDeletedComment(input)
    },
    retry: false,
  })
}
