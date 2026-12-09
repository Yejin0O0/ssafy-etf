import type { EtfListItem, EtfListResponse } from './types'

/**
 * 받은 페이지를 차례로 이어 한 목록으로 만든다 (MVP-L02).
 * 같은 종목코드가 여러 번 오면 먼저 받은 것 하나만 남긴다
 */
export function mergeEtfListPages(pages: readonly EtfListResponse[]): EtfListItem[] {
  const seen = new Set<string>()
  return pages
    .flatMap((page) => page.items)
    .filter((item) => {
      if (seen.has(item.ticker)) return false
      seen.add(item.ticker)
      return true
    })
}
