/** ETF 비교는 최대 2개다 (CMP-01) */
export const COMPARE_MAX = 2

/** 종목코드 형식. BE 요청 검사와 같다(영문 대문자·숫자 6자리) */
const TICKER = /^[0-9A-Z]{6}$/

export type ParsedCompareCodes = {
  /** 주소의 종목코드. 주소 순서 그대로이고 자르지 않는다. 담긴 ETF는 pickCompareCodes로 고른다 */
  codes: string[]
  /** 형식이 틀리거나 중복이라 버린 코드가 있다. 이때만 토스트를 띄운다 */
  dropped: boolean
}

/**
 * 주소 `?codes=`를 종목코드 목록으로 읽는다 (CMP-01 보충: 주소 정리).
 * 형식이 틀린 코드와 중복만 버리고 개수는 자르지 않는다. 없는 코드(상세 조회 404)는 조회해야 알 수 있어서,
 * 먼저 2개로 자르면 그 뒤 없는 코드를 뺄 때 다음 코드를 잃는다.
 */
export function parseCompareCodes(
  raw: string | null | (string | null)[] | undefined,
): ParsedCompareCodes {
  const joined = Array.isArray(raw) ? raw.filter((v) => v !== null).join(',') : (raw ?? '')
  const parts = joined.split(',').filter((part) => part !== '')
  const codes: string[] = []
  let dropped = false
  for (const part of parts) {
    if (!TICKER.test(part) || codes.includes(part)) dropped = true
    else codes.push(part)
  }
  return { codes, dropped }
}

/**
 * 주소의 코드에서 없는 코드(상세 조회 404)를 버린 뒤 앞의 2개를 담긴 ETF로 고른다 (CMP-01 보충: 주소 정리).
 * 3개 이상에서 뒤를 자르는 것은 버린 것으로 치지 않는다.
 */
export function pickCompareCodes(
  addressCodes: readonly string[],
  missing: readonly string[],
): string[] {
  return addressCodes.filter((code) => !missing.includes(code)).slice(0, COMPARE_MAX)
}

/** 담기. 이미 담긴 ETF거나 2개가 찼으면 그대로 둔다 (CMP-01 보충: 담기와 빼기) */
export function addCompareCode(codes: readonly string[], code: string): string[] {
  if (codes.includes(code) || codes.length >= COMPARE_MAX) return [...codes]
  return [...codes, code]
}

/** 빼기. 나머지 순서는 그대로다 */
export function removeCompareCode(codes: readonly string[], code: string): string[] {
  return codes.filter((c) => c !== code)
}
