import { useQuery } from '@tanstack/vue-query'
import { ETF_LIST_DEFAULT_SORT, ETF_LIST_SIZE, fetchEtfList } from './etfApi'
import { etfKeys } from './etfKeys'

/** 일반 목록 첫 페이지 (MVP-L01). 다음 페이지 불러오기는 무한 스크롤(MVP-L02)에서 붙인다 */
export function useEtfList() {
  return useQuery({
    queryKey: etfKeys.list(ETF_LIST_DEFAULT_SORT, ETF_LIST_SIZE),
    queryFn: ({ signal }) => fetchEtfList(0, ETF_LIST_SIZE, ETF_LIST_DEFAULT_SORT, signal),
  })
}
