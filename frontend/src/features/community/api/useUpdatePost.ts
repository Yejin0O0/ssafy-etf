import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { updatePost, type PostUpdateRequest } from './communityApi'
import { communityKeys } from './communityKeys'

/**
 * 게시글 수정 (MVP-C04). 작성처럼 다시 요청하지 않는다.
 * 성공하면 돌려받은 글로 상세를 바로 바꿔 '(수정됨)'을 보여주고, 커뮤니티 목록은 새로 읽게 한다.
 */
export function useUpdatePost() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ postId, body }: { postId: number; body: PostUpdateRequest }) =>
      updatePost(postId, body),
    retry: false,
    // 등록과 같이 오프라인 저장을 보류하지 않고 네트워크 오류로 처리한다
    networkMode: 'always',
    onSuccess: async (post) => {
      // 저장 전에 시작된 상세 조회가 늦게 끝나 저장된 글을 이전 내용으로 덮지 않게 먼저 멈춘다
      await queryClient.cancelQueries({ queryKey: communityKeys.detail(post.id), exact: true })
      queryClient.setQueryData(communityKeys.detail(post.id), post)
      // 목록은 뒤에서 다시 읽는다. 저장 완료(화면 이동)는 목록 조회를 기다리지 않는다.
      // 회원 페이지 글 목록은 들어올 때 다시 읽는다(staleTime 0). 다른 도메인 키는 여기서 만들지 않는다
      void queryClient.invalidateQueries({ queryKey: communityKeys.lists() })
    },
  })
}
