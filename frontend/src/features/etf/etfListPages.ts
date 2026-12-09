import type { EtfListItem, EtfListResponse } from './types'

/** 받은 페이지를 차례로 이어 한 목록으로 만든다 (MVP-L02) */
export function mergeEtfListPages(pages: readonly EtfListResponse[]): EtfListItem[] {
  return pages.flatMap((page) => page.items)
}
