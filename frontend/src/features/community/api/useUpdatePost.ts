import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { updatePost, type PostUpdateRequest } from './communityApi'
import { communityKeys } from './communityKeys'

/**
 * 게시글 수정 (MVP-C04). 작성처럼 다시 요청하지 않는다.
 * 성공하면 돌려받은 글로 상세를 바로 바꿔 '(수정됨)'을 보여주고, 커뮤니티·회원 페이지 목록은 새로 읽게 한다.
 */
export function useUpdatePost() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ postId, body }: { postId: number; body: PostUpdateRequest }) =>
      updatePost(postId, body),
    retry: false,
    onSuccess: (post) => {
      queryClient.setQueryData(communityKeys.detail(post.id), post)
      // 회원 페이지의 글 목록(useMemberPage)도 제목이 바뀐다
      return Promise.all([
        queryClient.invalidateQueries({ queryKey: communityKeys.lists() }),
        queryClient.invalidateQueries({ queryKey: ['member'] }),
      ])
    },
  })
}
