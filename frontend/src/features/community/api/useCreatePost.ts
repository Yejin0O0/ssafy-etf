import { useMutation, useQueryClient } from '@tanstack/vue-query'
import { createPost } from './communityApi'
import { communityKeys } from './communityKeys'

/**
 * 게시글 작성 (MVP-C03). 다시 요청하지 않는다: 응답만 유실됐을 때 다시 보내면 글이 중복될 수 있어 사용자가 직접 누른다.
 * 성공하면 목록을 새로 읽게 한다.
 */
export function useCreatePost() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: createPost,
    retry: false,
    // 기본값(online)은 오프라인이면 요청을 보내지 않고 기다려 실패 안내도 버튼 해제도 없다. 바로 보내 네트워크 오류로 처리한다
    networkMode: 'always',
    onSuccess: () => queryClient.invalidateQueries({ queryKey: communityKeys.lists() }),
  })
}
