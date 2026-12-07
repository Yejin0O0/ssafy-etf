import { MISSING } from './missing'

const WON = new Intl.NumberFormat('ko-KR', { maximumFractionDigits: 0 })

/** 원 단위 금액. 10234.5 → "10,235원", null → "-" */
export function formatWon(
  amount: number | null,
  { missing = MISSING }: { missing?: string } = {},
): string {
  if (amount === null) return missing
  return `${WON.format(amount)}원`
}
