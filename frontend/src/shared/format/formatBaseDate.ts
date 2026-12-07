import { MISSING } from './missing'

const YMD = /^(\d{4})-(\d{2})-(\d{2})$/

/** 기준일(YYYY-MM-DD) 표시. "2026-12-04" → "2026.12.04", short면 "12월 4일", 없거나 형식이 틀리면 "-" */
export function formatBaseDate(
  date: string | null,
  { style = 'full', missing = MISSING }: { style?: 'full' | 'short'; missing?: string } = {},
): string {
  const m = date ? YMD.exec(date) : null
  if (!m) return missing
  const [, y, mo, d] = m
  return style === 'short' ? `${Number(mo)}월 ${Number(d)}일` : `${y}.${mo}.${d}`
}
