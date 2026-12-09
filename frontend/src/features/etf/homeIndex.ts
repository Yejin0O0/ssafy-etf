import { etfClassTag, type ClassTag } from './etfRowLabels'
import type { EtfListItem, HomeEtfIndexItem, HomeIndex } from './types'

/** 홈 INDEX 코드 → 카드 이름·한 줄 설명 (MVP-H02, docs/data/home-index.md). Record라서 코드가 늘면 type-check가 잡는다 */
export const HOME_INDEX_LABEL: Record<HomeIndex, { name: string; description: string }> = {
  DOMESTIC_MARKET: { name: '국내 대표지수', description: '코스피200처럼 국내 시장 전체를 담아요' },
  US_MARKET: { name: '미국 대표지수', description: 'S&P500·나스닥100으로 미국 대형주를 담아요' },
  SEMICONDUCTOR: { name: '반도체', description: '반도체를 만드는 기업에 모아 투자해요' },
  AI_TECH: { name: 'AI·기술', description: 'AI와 기술 기업에 모아 투자해요' },
  SECONDARY_BATTERY: { name: '2차전지', description: '배터리 소재와 제조 기업에 모아 투자해요' },
  DOMESTIC_BOND: { name: '국내 채권', description: '나라가 발행한 채권에 투자해 이자를 받아요' },
  COVERED_CALL: {
    name: '커버드콜',
    description: '옵션을 팔아 받은 돈으로 분배금을 더 주는 구조예요',
  },
  REITS: { name: '리츠', description: '부동산에 투자하고 임대 수익을 나눠 받아요' },
}

/** 대표 ETF가 없을 때 카드와 히어로 요약에 쓰는 문구 (MVP-H02) */
export const NO_REPRESENTATIVE = '오늘은 대표 ETF가 없습니다'

/** 카드 상단·히어로 요약의 분류 태그. 명세에 없는 코드는 미확인(`-`)으로 본다 */
export function homeIndexClassTag(item: HomeEtfIndexItem): ClassTag {
  return etfClassTag(
    item.assetClass as EtfListItem['assetClass'],
    item.region as EtfListItem['region'],
  )
}
