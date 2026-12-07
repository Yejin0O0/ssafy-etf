import { type FormatPercentOptions, formatPercent } from './formatPercent'
import { MISSING } from './missing'

const MINUS = '−'

/** 등락률처럼 부호가 뜻을 가지는 비율. 0.0123 → "+1.23%", -0.0045 → "−0.45%", null → "-" */
export function formatSignedPercent(
  rate: number | null,
  { digits = 2, missing = MISSING }: FormatPercentOptions = {},
): string {
  if (rate === null) return missing
  const text = formatPercent(Math.abs(rate), { digits })
  if (Number.parseFloat(text) === 0) return text
  return `${rate > 0 ? '+' : MINUS}${text}`
}
