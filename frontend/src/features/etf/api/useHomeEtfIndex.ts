import { useQuery } from '@tanstack/vue-query'
import { fetchHomeEtfIndex } from './etfApi'
import { etfKeys } from './etfKeys'

const HOUR = 60 * 60 * 1000

/**
 * 홈 캐러셀의 오늘의 INDEX 세트 (MVP-H02). 화면을 켜 둔 채 KST 자정을 넘겨도
 * 1시간 안에 새 세트를 받는다. 탭에 돌아오면 오래된 세트를 바로 다시 받는다(기본값) (ADR 0034)
 */
export function useHomeEtfIndex() {
  return useQuery({
    queryKey: etfKeys.homeIndex(),
    queryFn: ({ signal }) => fetchHomeEtfIndex(signal),
    staleTime: HOUR,
    refetchInterval: HOUR,
  })
}
