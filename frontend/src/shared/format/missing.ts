import type { components } from '@/shared/api/schema'

/**
 * 값이 없을 때(null) 기본 표시. 결측 사유 '미확인'의 표시다(용어집 '결측 사유', FE 규약 '빈 값·누락값 표시').
 * 화면에서는 툴팁 "데이터 미확인"을 함께 붙인다. 미공개처럼 사유가 다르면 화면이 문구를 넘긴다.
 */
export const MISSING = '-'

/** 미확인 값 옆 툴팁 문구 */
export const MISSING_HINT = '데이터 미확인'

/** 응답 missingReasons의 값 (API 규약 4번). 생성된 명세 타입에서 가져온다. 미확인은 맵에 담기지 않아 값이 없다 */
export type MissingReasonCode = components['schemas']['EtfListItem']['missingReasons'][string]

const REASON_TEXT: Record<Exclude<MissingReasonCode, 'CHECKING'>, string> = {
  UNDISCLOSED: '미공개',
  NOT_APPLICABLE: '해당 없음',
}

/**
 * 결측 사유를 화면 문구로 바꾼다. 사유를 표시로 바꾸는 곳은 이 함수 하나다(FE 규약 '빈 값·누락값 표시').
 * 사유가 없으면 미확인(`-`), 확인 중은 "변동 확인 중"처럼 항목 이름을 앞에 붙인다.
 */
export function missingReasonText(
  reason: MissingReasonCode | undefined,
  { subject }: { subject?: string } = {},
): string {
  if (reason === undefined) return MISSING
  if (reason === 'CHECKING') return subject ? `${subject} 확인 중` : '확인 중'
  return REASON_TEXT[reason]
}
