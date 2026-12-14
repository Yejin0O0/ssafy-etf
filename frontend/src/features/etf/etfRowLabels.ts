import { MISSING } from '@/shared/format'

import type { EtfListItem } from './types'

type AssetClass = NonNullable<EtfListItem['assetClass']>
type Region = NonNullable<EtfListItem['region']>

// API 코드 값 → 화면 문구 (ERD 분류 코드, 분류 규칙). Record라서 명세에 값이 늘면 type-check가 빠진 문구를 잡는다
export const ASSET_CLASS_LABEL: Record<AssetClass, string> = {
  STOCK: '주식',
  BOND: '채권',
  COMMODITY: '원자재',
  REAL_ESTATE: '부동산',
  CURRENCY: '통화',
  MIXED: '혼합',
  OTHER: '기타',
}
export const REGION_LABEL: Record<Region, string> = {
  DOMESTIC: '국내',
  US: '미국',
  OTHER_OVERSEAS: '기타 해외',
}

/** 화면 문구와, 결측이 섞여 있어 '데이터 미확인' 툴팁을 붙일지 */
export type ClassTag = { text: string; missing: boolean }

/**
 * 목록 행의 분류 태그 (MVP-L01 보충). 자산 유형 1개이고, 주식이면 투자 지역을 함께 쓴다.
 * 결측은 분류 규칙을 따른다: 자산 유형이 없으면 `-`, 주식인데 투자 지역이 없으면 그 자리만 `-`.
 * 명세에 없는 코드가 오면 코드를 화면에 보이지 않고 미확인(`-`)으로 본다.
 */
export function etfClassTag(assetClass: AssetClass | null, region: Region | null): ClassTag {
  const assetLabel = assetClass === null ? undefined : ASSET_CLASS_LABEL[assetClass]
  if (assetLabel === undefined) return { text: MISSING, missing: true }
  if (assetClass !== 'STOCK') return { text: assetLabel, missing: false }
  const regionLabel = region === null ? undefined : REGION_LABEL[region]
  return { text: `${assetLabel}·${regionLabel ?? MISSING}`, missing: regionLabel === undefined }
}

export type LeverageBadge = '레버리지' | '인버스'

/**
 * 레버리지·인버스 배지 (용어집). 추종 배수가 음수면 인버스, 1보다 크면 레버리지다.
 * 추종 배수가 없으면 배지를 붙이지 않는다(분류 규칙 결측 처리).
 */
export function etfLeverageBadge(yieldMultiple: number | null): LeverageBadge | null {
  if (yieldMultiple === null) return null
  if (yieldMultiple < 0) return '인버스'
  if (yieldMultiple > 1) return '레버리지'
  return null
}
