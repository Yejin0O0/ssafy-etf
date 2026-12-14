import { MISSING } from './missing'

const FEE_RATE = new Intl.NumberFormat('ko-KR', {
  style: 'percent',
  maximumFractionDigits: 4,
  useGrouping: false,
})

/**
 * 보수·비용 비율(소수)을 %로 표시한다 (MVP-D04). 미국 지수 ETF는 0.0068%처럼 작아서 둘째 자리면 0.01%로 뭉개지므로
 * 넷째 자리까지 반올림한다. 표시 자릿수에서 0이 되는 양수는 실제 0%와 구분한다.
 */
export function formatFeeRate(rate: number | null): string {
  if (rate === null) return MISSING
  const formatted = FEE_RATE.format(rate)
  return rate > 0 && formatted === '0%' ? '0.0001% 미만' : formatted
}
