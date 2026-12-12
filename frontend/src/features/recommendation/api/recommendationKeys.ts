export const recommendationKeys = {
  all: ['recommendation'] as const,
  // 일반 목록 캐시(etf, list)와 따로 둔다. 정렬을 바꿔도 카드는 그대로다 (추천 갱신, MVP-L06)
  // 검색어마다 카드가 다르다. 검색어가 없으면 빈 문자열이다
  aiCard: (q?: string) => [...recommendationKeys.all, 'ai-card', q ?? ''] as const,
}
