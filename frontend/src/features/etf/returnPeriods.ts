import { MISSING, formatSignedPercent, missingReasonText } from '@/shared/format'

import type { EtfDetail, EtfDetailReturns } from './types'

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

/**
 * 상장일부터 기준일까지 꽉 찬 개월 수. 월말은 짧은 달의 마지막 날로 맞춘다(1월 31일부터 2월 28일까지는 1개월).
 * BE가 '해당 없음'을 판정할 때와 같은 셈이다. 형식이 틀리면 null
 */
function fullMonthsBetween(from: string, to: string): number | null {
  const a = YMD.exec(from)
  const b = YMD.exec(to)
  if (!a || !b) return null
  const months = (Number(b[1]) - Number(a[1])) * 12 + (Number(b[2]) - Number(a[2]))
  const lastDayOfToMonth = new Date(Date.UTC(Number(b[1]), Number(b[2]), 0)).getUTCDate()
  const fromDay = Math.min(Number(a[3]), lastDayOfToMonth)
  return Number(b[3]) < fromDay ? months - 1 : months
}

/**
 * 기간 수익률 칸 (MVP-D02). 값이 없는 기간은 `-`다. 상장 기간이 그 기간보다 짧은지는 BE가 판정해 해당 없음(`NOT_APPLICABLE`)으로
 * 보내고, 그때만 '상장 N개월'을 함께 보여준다. 사유가 없으면 미확인이다(ADR 0027). ETFro에 없는 값을 종가로 계산하지 않는다.
 */
export function returnPeriods(
  returns: EtfDetailReturns,
  listedDate: string | null,
  missingReasons: EtfDetail['missingReasons'],
): ReturnPeriod[] {
  const listedMonths =
    listedDate && returns.baseDate ? fullMonthsBetween(listedDate, returns.baseDate) : null
  return PERIODS.map(({ key, label, months }) => {
    const value = returns[key]
    const base = { key, label, emphasized: key === EMPHASIZED }
    if (value !== null) {
      return { ...base, text: formatSignedPercent(value), listedNote: null, missing: false }
    }
    const reason = missingReasons[`returns.${key}`]
    if (reason === undefined) return { ...base, text: MISSING, listedNote: null, missing: true }
    if (reason !== 'NOT_APPLICABLE') {
      return { ...base, text: missingReasonText(reason), listedNote: null, missing: false }
    }
    const shorter = listedMonths !== null && listedMonths >= 0 && listedMonths < months
    let listedNote: string | null = null
    if (shorter) listedNote = listedMonths === 0 ? '상장 1개월 미만' : `상장 ${listedMonths}개월`
    return { ...base, text: MISSING, listedNote, missing: false }
  })
}
