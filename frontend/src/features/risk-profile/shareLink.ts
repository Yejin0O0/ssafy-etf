import { findProfileTypeContent } from './profileTypeContent'
import type { RiskProfileResult } from './types'

/** 공유 링크의 `ref`이자 받는 쪽의 유입 채널 값 (GLOSSARY 유입 채널) */
export type ShareChannel = 'share' | 'copy'

// 공유 링크 코드 ↔ 화면 표시 (테스트 콘텐츠 6절). 결과 응답은 표시 이름을 주므로 링크에서 코드로 바꾼다
const PERIOD_CODES: Record<string, string> = { lt1y: '1년 안', '1to3y': '1~3년', gt3y: '3년+' }
const TOPIC_CODES: Record<string, string> = {
  semiconductor: '반도체',
  ai: 'AI·기술',
  battery: '2차전지',
  any: '상관없음',
}

function codeOf(codes: Record<string, string>, label: string): string | undefined {
  return Object.keys(codes).find((code) => codes[code] === label)
}

function labelOf(codes: Record<string, string>, value: unknown): string | null {
  return typeof value === 'string' && Object.hasOwn(codes, value) ? (codes[value] ?? null) : null
}

type ShareSource = Pick<RiskProfileResult, 'profileType' | 'investmentPeriod' | 'interestTopic'>

// 코드 표에 없는 값은 그 쿼리를 뺀다
function tagQuery(result: ShareSource): URLSearchParams {
  const query = new URLSearchParams()
  const period = codeOf(PERIOD_CODES, result.investmentPeriod)
  const topic = codeOf(TOPIC_CODES, result.interestTopic)
  if (period) query.set('period', period)
  if (topic) query.set('topic', topic)
  return query
}

/** 결과 링크 경로 (MVP-T08). 유형 코드·투자 기간·관심 분야·ref만 담고 결과 ID·답변은 담지 않는다 */
export function buildSharePath(result: ShareSource, ref: ShareChannel): string {
  const query = tagQuery(result)
  query.set('ref', ref)
  return `/share/${encodeURIComponent(result.profileType)}?${query}`
}

/**
 * 보내는 사람이 미리보기로 연 공유 화면에 붙이는 화면 이동 상태.
 * 주소에 넣지 않으므로 주소를 복사해 보내도 받는 사람의 조회는 그대로 센다 (MVP-T11)
 */
export const SHARE_PREVIEW_STATE = { sharePreview: true } as const

/** 보내는 사람의 미리보기로 연 공유 화면인지. 화면 이동 상태로 판단한다 */
export function isSharePreview(state: unknown): boolean {
  return typeof state === 'object' && state !== null && 'sharePreview' in state
    ? state.sharePreview === true
    : false
}

/** 받는 사람이 보는 공유 화면 경로. 보내는 사람이 미리 볼 때 쓰므로 ref를 넣지 않는다 */
export function buildSharedScreenPath(result: ShareSource): string {
  const query = tagQuery(result).toString()
  return `/test/shared/${encodeURIComponent(result.profileType)}${query ? `?${query}` : ''}`
}

export type SharedResult = {
  profileType: string
  investmentPeriod: string | null
  interestTopic: string | null
}

/**
 * 공유 화면이 보여 줄 값 (MVP-T09). 링크만으로 정해진다.
 * 유형 코드가 없거나 모르면 null, 모르는 period·topic은 그 태그만 없음이다
 */
export function readSharedResult(
  code: string | undefined,
  query: Record<string, unknown>,
): SharedResult | null {
  if (!code || !findProfileTypeContent(code)) return null
  return {
    profileType: code,
    investmentPeriod: labelOf(PERIOD_CODES, query.period),
    interestTopic: labelOf(TOPIC_CODES, query.topic),
  }
}

/** 링크의 ref를 유입 채널로 바꾼다. 없거나 모르는 값이면 없음(null) */
export function toChannel(ref: unknown): ShareChannel | null {
  return ref === 'share' || ref === 'copy' ? ref : null
}
