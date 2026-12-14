import { MISSING, formatSignedPercent } from '@/shared/format'

import type { EtfDetailReturns } from './types'

type ReturnKey = 'oneMonth' | 'threeMonth' | 'oneYear' | 'twoYear'

const PERIODS: { key: ReturnKey; label: string; months: number }[] = [
  { key: 'oneMonth', label: '1개월', months: 1 },
  { key: 'threeMonth', label: '3개월', months: 3 },
  { key: 'oneYear', label: '1년', months: 12 },
  { key: 'twoYear', label: '2년', months: 24 },
]
/** 1년 수익률을 강조한다 (MVP-D02) */
const EMPHASIZED: ReturnKey = 'oneYear'

export type ReturnPeriod = {
  key: ReturnKey
  label: string
  text: string
  emphasized: boolean
  /** 상장 기간이 그 기간보다 짧아 값이 없을 때 함께 보여줄 '상장 N개월' */
  listedNote: string | null
  /** 미확인이라 '데이터 미확인' 툴팁을 붙인다 */
  missing: boolean
}

const YMD = /^(\d{4})-(\d{2})-(\d{2})$/

/** 두 날짜(YYYY-MM-DD) 사이에 꽉 찬 개월 수. 형식이 틀리면 null */
function fullMonthsBetween(from: string, to: string): number | null {
  const a = YMD.exec(from)
  const b = YMD.exec(to)
  if (!a || !b) return null
  const months = (Number(b[1]) - Number(a[1])) * 12 + (Number(b[2]) - Number(a[2]))
  return Number(b[3]) < Number(a[3]) ? months - 1 : months
}

/**
 * 기간 수익률 칸 (MVP-D02). 값이 없는 기간은 `-`이고, 상장일부터 기준일까지가 그 기간보다 짧을 때만 '상장 N개월'을 함께 보여준다.
 * 그 밖의 결측(상장일·기준일 없음 포함)은 미확인이다. ETFro에 없는 값을 종가로 계산하지 않는다.
 */
export function returnPeriods(
  returns: EtfDetailReturns,
  listedDate: string | null,
): ReturnPeriod[] {
  const listedMonths =
    listedDate && returns.baseDate ? fullMonthsBetween(listedDate, returns.baseDate) : null
  return PERIODS.map(({ key, label, months }) => {
    const value = returns[key]
    const base = { key, label, emphasized: key === EMPHASIZED }
    if (value !== null) {
      return { ...base, text: formatSignedPercent(value), listedNote: null, missing: false }
    }
    const isShorter = listedMonths !== null && listedMonths >= 0 && listedMonths < months
    if (!isShorter) return { ...base, text: MISSING, listedNote: null, missing: true }
    const listedNote = listedMonths === 0 ? '상장 1개월 미만' : `상장 ${listedMonths}개월`
    return { ...base, text: MISSING, listedNote, missing: false }
  })
}
