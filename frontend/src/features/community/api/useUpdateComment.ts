import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { useAuthStore } from '@/features/auth'
import { ApiError, createAuthCanceledError } from '@/shared/api'
import {
  updateComment,
  type CommentItem,
  type CommentListResponse,
  type CommentUpdateRequest,
} from './communityApi'
import { communityKeys } from './communityKeys'

type Variables = { postId: number; commentId: number; body: CommentUpdateRequest }

/**
 * 댓글 수정 (MVP-C08). 작성처럼 다시 요청하지 않는다.
 * 성공하면 돌려받은 댓글로 그 댓글만 바꿔 새 본문과 '(수정됨)'을 바로 보여준다. 댓글 수는 바뀌지 않아 상세·글 목록은 다시 읽지 않는다.
 */
export function useUpdateComment() {
  const queryClient = useQueryClient()
  const auth = useAuthStore()

  const comments = (postId: number) => ({ queryKey: communityKeys.comments(postId), exact: true })

  /** 요청 중 로그인이 바뀌었다. 앞 계정의 결과(isOwner)를 넣지 않고, 진행 중인 낡은 조회를 멈춘 뒤 지금 계정으로 다시 읽는다 */
  async function revalidateAfterSessionChange(postId: number): Promise<never> {
    await queryClient.cancelQueries(comments(postId))
    void queryClient.invalidateQueries(comments(postId))
    throw createAuthCanceledError()
  }

  return useMutation({
    mutationFn: async ({ postId, commentId, body }: Variables) => {
      const generation = auth.generation
      let saved: CommentItem
      try {
        saved = await updateComment(postId, commentId, body)
      } catch (error) {
        if (generation === auth.generation) throw error
        return revalidateAfterSessionChange(postId)
      }
      if (generation !== auth.generation) return revalidateAfterSessionChange(postId)
      // 저장 전에 시작된 목록 조회가 늦게 끝나 고친 댓글을 이전 본문으로 덮지 않게 먼저 멈춘다
      await queryClient.cancelQueries(comments(postId))
      // 멈추기를 기다리는 사이에도 로그인이 바뀔 수 있어 캐시에 쓰기 직전에 다시 본다
      if (generation !== auth.generation) return revalidateAfterSessionChange(postId)
      const replace = (item: CommentItem) => (item.id === saved.id ? saved : item)
      queryClient.setQueryData<CommentListResponse>(communityKeys.comments(postId), (old) =>
        old ? { ...old, items: old.items.map(replace) } : old,
      )
      // 첫 목록을 받기 전에 등록이 확인된 댓글도 바꾼다
      queryClient.setQueryData<CommentItem[]>(communityKeys.confirmedComments(postId), (old) =>
        old?.map(replace),
      )
      // 다시 읽기는 뒤에서 한다. 저장 완료(입력창 닫기)는 다시 읽기를 기다리지 않는다
      void queryClient.invalidateQueries(comments(postId))
      return saved
    },
    retry: false,
    // 등록과 같이 오프라인 저장을 보류하지 않고 네트워크 오류로 처리한다
    networkMode: 'always',
    onError: (error, { postId, commentId }) => {
      if (!(error instanceof ApiError)) return
      if (error.code === 'POST_NOT_FOUND') {
        // 그사이 삭제된 글이면 뒤로 가기로 남은 캐시가 보이지 않게 지운다
        queryClient.removeQueries({ queryKey: communityKeys.detail(postId) })
        void queryClient.invalidateQueries({ queryKey: communityKeys.lists() })
      } else if (error.code === 'COMMENT_NOT_FOUND' || error.code === 'FORBIDDEN') {
        // 지워진 댓글은 목록 전에 확인된 댓글에서도 빼야 다시 읽은 목록에 되살아나지 않는다
        if (error.code === 'COMMENT_NOT_FOUND') {
          queryClient.setQueryData<CommentItem[]>(communityKeys.confirmedComments(postId), (old) =>
            old?.filter((item) => item.id !== commentId),
          )
        }
        // 지워졌거나 내 댓글이 아니게 된 댓글을 지금 상태로 다시 읽는다.
        // 무효화만 하면 진행 중인 첫 조회(지우기 전 목록)를 재사용할 수 있어 먼저 멈춘다
        void queryClient
          .cancelQueries(comments(postId))
          .then(() => queryClient.invalidateQueries(comments(postId)))
      }
    },
  })
}
