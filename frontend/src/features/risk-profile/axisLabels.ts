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
