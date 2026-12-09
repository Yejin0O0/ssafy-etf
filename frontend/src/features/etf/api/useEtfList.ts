import { computed, toValue, type MaybeRefOrGetter } from 'vue'
import { useQuery } from '@tanstack/vue-query'
import type { EtfListSort } from '../types'
import { ETF_LIST_SIZE, fetchEtfList } from './etfApi'
import { etfKeys } from './etfKeys'

/**
 * 일반 목록 첫 페이지 (MVP-L01·L08). 정렬이 바뀌면 쿼리 키가 바뀌어 그 정렬의 첫 페이지부터 다시 받는다.
 * 다음 페이지 불러오기는 무한 스크롤(MVP-L02)에서 붙인다
 */
export function useEtfList(sort: MaybeRefOrGetter<EtfListSort>) {
  return useQuery({
    queryKey: computed(() => etfKeys.list(toValue(sort), ETF_LIST_SIZE)),
    queryFn: ({ signal }) => fetchEtfList(0, ETF_LIST_SIZE, toValue(sort), signal),
    // 다른 탭을 보고 돌아온 것만으로 보이는 목록을 바꾸지 않는다. 새 종가로 바꿀지는 사용자가 정한다
    // ('새로 보기', MVP-L01·L02·L06·L08 공통: 화면 유지와 갱신). 목록 재진입 때는 그대로 다시 조회한다
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  })
}
