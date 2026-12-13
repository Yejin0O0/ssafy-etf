import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { communityKeys } from './communityKeys'
import { deletePost } from './communityApi'

/**
 * 게시글 삭제 (MVP-C05). 성공하면 지운 글이 남은 캐시를 지운다.
 * 목록은 무효로 두면 다시 열 때 옛 목록이 잠깐 보여서 지우고, 상세·댓글은 다시 불러 404가 나지 않게 지운다
 */
export function useDeletePost() {
  const queries = useQueryClient()
  return useMutation({
    mutationFn: (postId: number) => deletePost(postId),
    onSuccess: (_, postId) => {
      queries.removeQueries({ queryKey: communityKeys.lists() })
      // 회원 페이지의 글 목록(useMemberPage: ['member', 회원 ID, 'posts', 페이지])
      queries.removeQueries({
        predicate: ({ queryKey }) => queryKey[0] === 'member' && queryKey[2] === 'posts',
      })
      queries.removeQueries({ queryKey: communityKeys.detail(postId) })
    },
  })
}
