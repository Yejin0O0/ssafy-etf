export const recommendationKeys = {
  all: ['recommendation'] as const,
  // 일반 목록 캐시(etf, list)와 따로 둔다. 정렬을 바꿔도 카드는 그대로다 (추천 갱신, MVP-L06)
  aiCard: () => [...recommendationKeys.all, 'ai-card'] as const,
}
