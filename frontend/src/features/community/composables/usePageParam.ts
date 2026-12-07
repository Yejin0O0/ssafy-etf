export function normalizePageParam(raw: string | undefined): number {
  const num = Number(raw)
  if (!raw || !Number.isInteger(num) || num < 1) return 1
  return num
}

export function toApiPage(screenPage: number): number {
  return screenPage - 1
}
