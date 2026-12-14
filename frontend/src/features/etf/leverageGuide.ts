/**
 * 레버리지·인버스 ETF의 배수 안내 배지 문구 (MVP-D05, 용어집 '배수 안내'). 배수는 ETFro 추종 배수다.
 * 1배, 1배보다 작은 양수, 추종 배수를 모르는 경우는 안내하지 않는다(레버리지·인버스 배지와 같은 기준).
 */
export function leverageGuide(yieldMultiple: number | null): string | null {
  if (yieldMultiple === null) return null
  if (yieldMultiple > 1) return `지수 하루 수익률의 ${yieldMultiple}배를 따라가요`
  if (yieldMultiple === -1) return '지수 하루 수익률을 반대로 따라가요'
  if (yieldMultiple < 0) return `지수 하루 수익률의 반대 방향 ${-yieldMultiple}배를 따라가요`
  return null
}
