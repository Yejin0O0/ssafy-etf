import { formatBaseDate } from '@/shared/format'

export type CompareBaseDates = {
  /** 열의 날짜가 모두 같을 때 항목 이름 쪽에 한 번 쓰는 'YYYY.MM.DD 기준' */
  shared: string | null
  /** 날짜가 다를 때 각 값 옆에 쓰는 기준일. 열 순서와 같다 */
  perColumn: (string | null)[]
}

const label = (date: string | null) => (date === null ? null : `${formatBaseDate(date)} 기준`)

/**
 * 영역별 기준일을 둘 자리 (CMP-02 보충: 기준일과 결측, MVP-D07).
 * 열의 날짜가 모두 같으면 항목 이름 쪽에 한 번, 다르면(한쪽만 있는 경우 포함) 각 값 옆에 둔다.
 */
export function compareBaseDates(dates: readonly (string | null)[]): CompareBaseDates {
  const first = dates[0] ?? null
  const same = first !== null && dates.every((d) => d === first)
  if (same) return { shared: label(first), perColumn: dates.map(() => null) }
  return { shared: null, perColumn: dates.map(label) }
}
