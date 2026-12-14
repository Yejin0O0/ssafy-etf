import { useQuery } from '@tanstack/vue-query'
import { computed, type MaybeRefOrGetter, toValue } from 'vue'

import { fetchEtfDetail } from './etfApi'
import { etfKeys } from './etfKeys'

/** ETF 상세 (MVP-D01). 공개 데이터라 로그인 상태와 상관없이 같은 캐시를 쓴다 */
export function useEtfDetail(ticker: MaybeRefOrGetter<string>) {
  return useQuery({
    queryKey: computed(() => etfKeys.detail(toValue(ticker))),
    queryFn: ({ signal }) => fetchEtfDetail(toValue(ticker), signal),
    enabled: computed(() => toValue(ticker) !== ''),
  })
}
