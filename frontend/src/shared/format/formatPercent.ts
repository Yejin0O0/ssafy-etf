import { MISSING } from './missing'

export type FormatPercentOptions = {
  /** 소수점 자릿수. 기본 2 */
  digits?: number
  /** 값이 없을 때 문구. 기본 MISSING('-', 결측 사유 미확인). 미공개처럼 사유가 다르면 넘긴다 */
  missing?: string
}

/** 소수 비율을 %로 표시한다. 0.1234 → "12.34%", null → "-" */
export function formatPercent(
  rate: number | null,
  { digits = 2, missing = MISSING }: FormatPercentOptions = {},
): string {
  if (rate === null) return missing
  return `${(rate * 100).toFixed(digits)}%`
}
