import { MISSING } from './missing'

const KST_FMT = new Intl.DateTimeFormat('ko-KR', {
  timeZone: 'Asia/Seoul',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
})

/** ISO 8601 날짜시간 문자열에서 날짜 부분만 YYYY.MM.DD로 표시한다 (KST 기준) */
export function formatPostDate(
  iso: string | null,
  { missing = MISSING }: { missing?: string } = {},
): string {
  if (!iso) return missing
  const d = new Date(iso)
  if (isNaN(d.getTime())) return missing
  const parts = KST_FMT.formatToParts(d)
  const y = parts.find((p) => p.type === 'year')!.value
  const mo = parts.find((p) => p.type === 'month')!.value
  const day = parts.find((p) => p.type === 'day')!.value
  return `${y}.${mo}.${day}`
}
