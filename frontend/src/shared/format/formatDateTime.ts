import { MISSING } from './missing'

/** ISO 8601 날짜시간 문자열에서 날짜 부분만 YYYY.MM.DD로 표시한다 */
export function formatPostDate(
  iso: string | null,
  { missing = MISSING }: { missing?: string } = {},
): string {
  if (!iso) return missing
  const d = new Date(iso)
  if (isNaN(d.getTime())) return missing
  const y = d.getFullYear()
  const mo = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}.${mo}.${day}`
}
