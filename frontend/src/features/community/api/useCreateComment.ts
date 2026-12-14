import { useMutation, useQueryClient, type QueryFilters } from '@tanstack/vue-query'
import { useAuthStore } from '@/features/auth'
import { ApiError, createAuthCanceledError } from '@/shared/api'
import {
  createComment,
  type CommentCreateRequest,
  type CommentItem,
  type CommentListResponse,
} from './communityApi'
import { communityKeys } from './communityKeys'

/**
 * 댓글 작성 (MVP-C07). 다시 요청하지 않는다: 응답만 유실됐을 때 다시 보내면 댓글이 중복될 수 있어 사용자가 직접 누른다.
 * 성공하면 그 글의 댓글 목록(상세의 댓글 수)·상세와 커뮤니티 목록의 댓글 수를 새로 읽게 한다.
 * 회원 페이지 글 목록은 들어올 때 다시 읽는다(staleTime 0).
 */
export function useCreateComment() {
  const queryClient = useQueryClient()
  const auth = useAuthStore()

  async function revalidateAfterSessionChange(postId: number) {
    const affected: QueryFilters[] = [
      { queryKey: communityKeys.comments(postId), exact: true },
      { queryKey: communityKeys.detail(postId), exact: true },
      { queryKey: communityKeys.lists() },
    ]
    await Promise.all(affected.map((filter) => queryClient.cancelQueries(filter)))
    for (const filter of affected) void queryClient.invalidateQueries(filter)
  }

  return useMutation({
    mutationFn: async ({ postId, body }: { postId: number; body: CommentCreateRequest }) => {
      const generation = auth.generation
      let created: CommentItem
      try {
        created = await createComment(postId, body)
      } catch (error) {
        if (generation === auth.generation) throw error
        await revalidateAfterSessionChange(postId)
        throw createAuthCanceledError()
      }
      if (generation !== auth.generation) {
        await revalidateAfterSessionChange(postId)
        throw createAuthCanceledError()
      }
      return created
    },
    retry: false,
    // 기본값(online)은 오프라인이면 요청을 보내지 않고 기다려 실패 안내도 버튼 해제도 없다. 바로 보내 네트워크 오류로 처리한다
    networkMode: 'always',
    // 다시 읽기는 뒤에서 한다. 등록 완료(입력 비우기·잠금 풀기)는 다시 읽기를 기다리지 않는다
    onSuccess: (created, { postId }) => {
      const comments = { queryKey: communityKeys.comments(postId), exact: true }
      // 첫 목록 조회가 끝나지 않았어도 서버가 확인한 댓글은 별도로 보여 준다.
      // 불완전한 목록을 전체 댓글 목록으로 취급하지 않는다.
      queryClient.setQueryData<CommentItem[]>(
        communityKeys.confirmedComments(postId),
        (old = []) => [...old.filter((comment) => comment.id !== created.id), created],
      )
      // 캐시 없는 최초 조회도 취소해야 저장 이전의 요청을 재사용하지 않는다.
      // 멈춘 뒤 응답으로 받은 댓글을 목록 끝(오래된 순)에 바로 넣어, 다시 읽기가 늦거나 실패해도 새 댓글과 개수가 보인다
      void queryClient.cancelQueries(comments).then(() => {
        queryClient.setQueryData<CommentListResponse>(comments.queryKey, (old) =>
          old ? { ...old, items: [...old.items.filter((c) => c.id !== created.id), created] } : old,
        )
        return queryClient.invalidateQueries(comments)
      })
      void queryClient.invalidateQueries({ queryKey: communityKeys.detail(postId), exact: true })
      void queryClient.invalidateQueries({ queryKey: communityKeys.lists() })
    },
    // 그사이 삭제된 글이면 뒤로 가기로 남은 캐시가 보이지 않게 지운다
    onError: (error, { postId }) => {
      if (error instanceof ApiError && error.code === 'POST_NOT_FOUND') {
        queryClient.removeQueries({ queryKey: communityKeys.detail(postId) })
        void queryClient.invalidateQueries({ queryKey: communityKeys.lists() })
      }
    },
  })
}
