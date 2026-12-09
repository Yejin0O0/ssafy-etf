import type { HomeIndex } from '../types'
import type { Scene } from './sceneKit'
import { batteryScene, buildingsScene, networkScene } from './moreScenes'
import { barsScene, blocksScene, chipScene, dotsScene, pieScene } from './scenes'

/**
 * 홈 INDEX별 카드 그림. 그림이 그 홈 INDEX가 담는 것을 보여 주고, 커서를 올리면 그 뜻대로 반응한다.
 * 국내 대표지수: 시가총액만큼 큰 기업 블록 · 미국 대표지수: 500개 종목 도트 · 반도체: 칩과 신호 ·
 * AI·기술: 신경망 · 2차전지: 충전되는 셀 · 국내 채권: 이자 칸과 만기 원금 · 커버드콜: 나눠 주는 분배금 · 리츠: 임대료를 내는 건물
 */
export const HOME_INDEX_SCENE: Record<HomeIndex, () => Scene> = {
  DOMESTIC_MARKET: blocksScene,
  US_MARKET: dotsScene,
  SEMICONDUCTOR: chipScene,
  AI_TECH: networkScene,
  SECONDARY_BATTERY: batteryScene,
  DOMESTIC_BOND: barsScene,
  COVERED_CALL: pieScene,
  REITS: buildingsScene,
}
