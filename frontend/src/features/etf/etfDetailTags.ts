import { MISSING } from '@/shared/format'

import { ASSET_CLASS_LABEL, REGION_LABEL } from './etfRowLabels'
import type { EtfDetail } from './types'

export type EtfDetailTag = {
  kind: 'assetClass' | 'region' | 'currencyHedge' | 'theme'
  /** 무엇의 값인지 태그 앞에 붙이는 이름표 */
  label: string
  text: string
  /** 미확인이라 '데이터 미확인' 툴팁을 붙인다 */
  missing: boolean
}

const OVERSEAS: ReadonlySet<EtfDetail['region']> = new Set(['US', 'OTHER_OVERSEAS'])

/**
 * 상세 분류 태그 (MVP-D02, 분류 규칙). 자산 유형, 주식일 때만 투자 지역, 해외 투자일 때만 환헤지 여부, 서비스 분류 테마 순서다.
 * 환헤지 여부는 국내이거나 투자 지역·환헤지 여부를 모르면 붙이지 않는다. 테마가 없거나 미확인이면 붙이지 않는다.
 */
export function etfDetailTags(
  detail: Pick<EtfDetail, 'assetClass' | 'region' | 'currencyHedged' | 'themes'>,
): EtfDetailTag[] {
  const assetLabel = detail.assetClass === null ? undefined : ASSET_CLASS_LABEL[detail.assetClass]
  // 자산 유형을 몰라도 환헤지 여부와 테마는 따로 정해지므로 이어서 붙인다
  const tags: EtfDetailTag[] = [
    {
      kind: 'assetClass',
      label: '자산 유형',
      text: assetLabel ?? MISSING,
      missing: assetLabel === undefined,
    },
  ]
  if (detail.assetClass === 'STOCK') {
    const regionLabel = detail.region === null ? undefined : REGION_LABEL[detail.region]
    tags.push({
      kind: 'region',
      label: '투자 지역',
      text: regionLabel ?? MISSING,
      missing: regionLabel === undefined,
    })
  }
  if (OVERSEAS.has(detail.region) && detail.currencyHedged !== null) {
    tags.push({
      kind: 'currencyHedge',
      label: '환헤지',
      text: detail.currencyHedged ? '환헤지' : '환노출',
      missing: false,
    })
  }
  for (const theme of detail.themes ?? [])
    tags.push({ kind: 'theme', label: '테마', text: theme, missing: false })
  return tags
}
