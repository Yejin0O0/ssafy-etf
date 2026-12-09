import { MISSING } from './missing'

const EOK = 100_000_000
const EOK_PER_JO = 10_000
const EOK_FORMAT = new Intl.NumberFormat('ko-KR', { maximumFractionDigits: 0 })
const JO_FORMAT = new Intl.NumberFormat('ko-KR', {
  minimumFractionDigits: 1,
  maximumFractionDigits: 1,
})

/** 큰 금액(순자산총액·거래대금). 123_400_000_000 → "1,234억 원", 5_230_000_000_000 → "5.2조 원", null → "-" */
export function formatLargeWon(
  amount: number | null,
  { missing = MISSING }: { missing?: string } = {},
): string {
  if (amount === null) return missing
  // 단위는 억 원으로 반올림한 값으로 고른다. 그래야 9,999.6억 원이 "10,000억 원"이 아니라 "1.0조 원"이 된다.
  // 조 원 숫자는 원금액에서 바로 반올림한다. 억 원 값을 다시 반올림하면 1조 499.6억 원이 "1.1조 원"이 된다
  const eok = Math.round(amount / EOK)
  if (eok >= EOK_PER_JO) return `${JO_FORMAT.format(amount / (EOK * EOK_PER_JO))}조 원`
  return `${EOK_FORMAT.format(eok)}억 원`
}
