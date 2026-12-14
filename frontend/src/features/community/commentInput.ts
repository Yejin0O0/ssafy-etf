import { normalizeUserText, userTextLength } from '@/shared/format'

/** 댓글 글자 수 한도 (MVP-C07·C08). 서버 CommentCreateRequest와 같다 */
export const COMMENT_MAX_LENGTH = 500

/** 정리한 값이 비었거나 한도를 넘으면 안내 문구, 괜찮으면 null */
export function commentInputError(value: string): string | null {
  const length = userTextLength(normalizeUserText(value))
  if (length === 0) return '댓글을 입력해 주세요.'
  if (length > COMMENT_MAX_LENGTH) return `댓글은 ${COMMENT_MAX_LENGTH}자까지 쓸 수 있어요.`
  return null
}
