import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { useAuthStore } from '@/features/auth'
import { ApiError, createAuthCanceledError } from '@/shared/api'
import { communityKeys } from './communityKeys'
import { deletePost } from './communityApi'

/**
 * 게시글 삭제 (MVP-C05). 지웠거나 이미 지워진 글(POST_NOT_FOUND)이면 그 글이 남은 캐시를 지운다.
 * 목록은 무효로 두면 다시 열 때 옛 목록이 잠깐 보여서 지우고, 상세·댓글도 지운다.
 * 요청 중 로그인 세대가 바뀌면 결과를 캐시·화면에 반영하지 않고 취소 오류로 끝낸다(FE 컨벤션 '인증 상태 변경 중 요청').
 * 서버에서 이미 처리된 삭제는 남을 수 있다
 */
export function useDeletePost() {
  const auth = useAuthStore()
  const queries = useQueryClient()

  function removeDeletedPost(postId: number) {
    queries.removeQueries({ queryKey: communityKeys.lists() })
    // 회원 페이지의 글 목록(useMemberPage: ['member', 회원 ID, 'posts', 페이지])
    queries.removeQueries({
      predicate: ({ queryKey }) => queryKey[0] === 'member' && queryKey[2] === 'posts',
    })
    queries.removeQueries({ queryKey: communityKeys.detail(postId) })
  }

  return useMutation({
    // 오프라인이면 멈춰 있다가 계정이 바뀐 뒤 보내지 않도록 바로 보내고, 실패는 실패로 보인다
    networkMode: 'always',
    mutationFn: async (postId: number) => {
      const generation = auth.generation
      try {
        await deletePost(postId)
      } catch (cause) {
        if (generation !== auth.generation) throw createAuthCanceledError()
        if (cause instanceof ApiError && cause.code === 'POST_NOT_FOUND') removeDeletedPost(postId)
        throw cause
      }
      if (generation !== auth.generation) throw createAuthCanceledError()
      removeDeletedPost(postId)
    },
    retry: false,
  })
}
