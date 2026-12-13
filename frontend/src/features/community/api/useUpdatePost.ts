import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { updatePost, type PostUpdateRequest } from './communityApi'
import { communityKeys } from './communityKeys'

/**
 * 게시글 수정 (MVP-C04). 작성처럼 다시 요청하지 않는다.
 * 성공하면 돌려받은 글로 상세를 바로 바꿔 '(수정됨)'을 보여주고, 목록은 새로 읽게 한다.
 */
export function useUpdatePost() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ postId, body }: { postId: number; body: PostUpdateRequest }) =>
      updatePost(postId, body),
    retry: false,
    onSuccess: (post) => {
      queryClient.setQueryData(communityKeys.detail(post.id), post)
      return queryClient.invalidateQueries({ queryKey: communityKeys.lists() })
    },
  })
}
