import { normalizeUserText, userTextLength } from '@/shared/format'

/** 제목·본문 글자 수 한도 (MVP-C03·C04). 서버 PostCreateRequest와 같다 */
export const POST_TITLE_MAX_LENGTH = 50
export const POST_CONTENT_MAX_LENGTH = 2000

const LABEL = { title: '제목', content: '본문' } as const
const MAX = { title: POST_TITLE_MAX_LENGTH, content: POST_CONTENT_MAX_LENGTH } as const

/** 정리한 값이 비었거나 한도를 넘으면 안내 문구, 괜찮으면 null */
export function postInputError(field: 'title' | 'content', value: string): string | null {
  const length = userTextLength(normalizeUserText(value))
  if (length === 0) return `${LABEL[field]}을 입력해 주세요.`
  if (length > MAX[field]) {
    return `${LABEL[field]}은 ${MAX[field].toLocaleString('ko-KR')}자까지 쓸 수 있어요.`
  }
  return null
}
