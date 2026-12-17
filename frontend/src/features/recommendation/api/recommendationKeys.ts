import type { TestResultCandidatesInput } from '../types'

export const recommendationKeys = {
  all: ['recommendation'] as const,
  // 일반 목록 캐시(etf, list)와 따로 둔다. 정렬을 바꿔도 카드는 그대로다 (추천 갱신, MVP-L06)
  // 카드는 검색어·뺀 조건(자연어 검색 drop)과 기록마다 다르다. 검색어가 없으면 빈 문자열, 기록 번호를 모르면 0이다
  aiCard: (q: string | undefined, drop: readonly string[], entryId: number) =>
    [...recommendationKeys.all, 'ai-card', q ?? '', q ? [...drop] : [], entryId] as const,
  // 결과 페이지 후보는 결과 값마다 따로 둔다. 추천 갱신 규칙을 따르지 않는다 (MVP-T05)
  testResultCandidates: (input: TestResultCandidatesInput | null) =>
    [...recommendationKeys.all, 'test-result', input] as const,
}
