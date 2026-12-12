import { toChannel, type ShareChannel } from './shareLink'
import type { RiskProfileQuestionList, RiskProfileResultSubmitRequest } from './types'

/** 이 시도를 어디서 시작했는지. 공유 화면에서 왔으면 링크의 ref가 유입 채널이다 (MVP-T10) */
export type SubmitEntry = {
  entryPath: RiskProfileResultSubmitRequest['entryPath']
  channel: ShareChannel | null
}

export const HOME_ENTRY: SubmitEntry = { entryPath: 'home', channel: null }

/**
 * 시작 화면 주소의 쿼리로 진입 경로를 정한다. 공유 화면 [나도 하러 가기]는 `/test?entry=share&ref=…`로 온다.
 * 그 밖에는 홈에서 온 시작이다 (routes.md /test)
 */
export function readSubmitEntry(query: Record<string, unknown>): SubmitEntry {
  return query.entry === 'share'
    ? { entryPath: 'share', channel: toChannel(query.ref) }
    : HOME_ENTRY
}

/**
 * 제출 본문 (MVP-T04 보충). 받은 문항 순서대로 답을 담는다. 유입 채널이 없음이면 channel을 뺀다.
 * 답하지 않은 문항이 있으면 만들지 않는다(전 문항 필수, MVP-T03)
 */
export function buildSubmitRequest(
  attemptId: string,
  list: RiskProfileQuestionList,
  answers: Record<string, string>,
  entry: SubmitEntry = HOME_ENTRY,
): RiskProfileResultSubmitRequest | null {
  const picked = list.items.map((q) => ({
    questionId: q.questionId,
    optionId: answers[q.questionId],
  }))
  if (picked.some((a) => !a.optionId)) return null
  return {
    attemptId,
    questionVersion: list.questionVersion,
    answers: picked as RiskProfileResultSubmitRequest['answers'],
    entryPath: entry.entryPath,
    ...(entry.channel ? { channel: entry.channel } : {}),
  }
}
