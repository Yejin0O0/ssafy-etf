import type { RiskProfileAxis } from './types'

// 세 가지 기준의 화면 이름과 판정값 이름 (테스트 콘텐츠 1절). 순서는 흔들림-담는 방식-받는 방식
export const AXIS_LABELS: Record<
  RiskProfileAxis['axis'],
  { name: string; ends: [string, string]; sides: Partial<Record<RiskProfileAxis['side'], string>> }
> = {
  SWING: { name: '가격이 출렁일 때', ends: ['신중', '느긋'], sides: { S: '신중', D: '느긋' } },
  BASKET: {
    name: '담는 방식',
    ends: ['골고루', '콕 집어서'],
    sides: { M: '골고루', T: '콕 집어서' },
  },
  PAYOUT: {
    name: '받는 방식',
    ends: ['꼬박꼬박', '모아서 크게'],
    sides: { I: '꼬박꼬박', G: '모아서 크게' },
  },
}

// 결과 화면에서 고른 쪽을 한 문장 조각으로 보여 준다 (목업 결과 화면의 메모 칩). [앞 말, 고른 쪽]
export const SIDE_PICKS: Record<RiskProfileAxis['side'], [string, string]> = {
  S: ['가격이 출렁이면', '신중하게'],
  D: ['가격이 출렁여도', '느긋하게'],
  M: ['여러 곳에', '골고루 담고'],
  T: ['관심 분야에', '콕 집어 담고'],
  I: ['수익은', '꼬박꼬박 받아요'],
  G: ['수익은', '모아서 크게 받아요'],
}
