import { MISSING } from './missing'

const FEE_DIGITS = 4

/**
 * 보수·비용 비율(소수)을 %로 표시한다 (MVP-D04). 미국 지수 ETF는 0.0068%처럼 작아서 둘째 자리면 0.01%로 뭉개지므로
 * 넷째 자리까지 반올림하고 끝의 0은 뺀다. 0은 결측이 아니라 '0%'다.
 */
export function formatFeeRate(rate: number | null): string {
  if (rate === null) return MISSING
  const fixed = (rate * 100).toFixed(FEE_DIGITS)
  return `${fixed.replace(/\.?0+$/, '')}%`
}
