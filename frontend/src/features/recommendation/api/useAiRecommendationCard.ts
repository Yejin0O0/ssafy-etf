import { computed, shallowRef, toValue, watch, type MaybeRefOrGetter } from 'vue'
import { useQuery, useQueryClient } from '@tanstack/vue-query'
import { useRoute } from 'vue-router'
import { useAuthStore } from '@/features/auth'
import { readGuestResult } from '@/features/risk-profile'
import { ApiError } from '@/shared/api'
import { aiRecommendationCardView, guestCardInput } from '../aiRecommendationCardView'
import { fetchAiRecommendationCard } from './recommendationApi'
import { recommendationKeys } from './recommendationKeys'
import type { AiRecommendationCardResponse } from '../types'

/** 받은 카드와 요청할 때의 로그인 상태 */
type FetchedCard = { card: AiRecommendationCardResponse; isLoggedIn: boolean }

/**
 * AI 추천 카드 (MVP-L06). 추천 갱신(목록에 새로 들어올 때·새로고침·검색 실행·해제·'새로 보기')에만 다시 조회한다.
 * 정렬 변경은 카드를 바꾸지 않고, 뒤로·앞으로가기(`restore`)는 그 기록에서 받은 카드를 그대로 쓴다.
 * 관심 ETF 등록·삭제와 테스트 재응시는 다음 추천 갱신 때 반영된다.
 *
 * 회원은 서버가 계정의 테스트 결과와 관심 ETF를 읽고, 비회원은 같은 탭에 보관한 결과를 실어 보낸다.
 * 로그인 상태가 바뀌면 인증 동기화(syncQueriesWithAuth)가 카드를 지우고 새 인증 기준으로 다시 부른다.
 */
export function useAiRecommendationCard({
  restore = false,
  isRestoring,
  historyEntryKey,
  q,
}: {
  restore?: boolean
  /** 같은 화면에서 주소가 바뀐 이동이 뒤로·앞으로가기인지 */
  isRestoring?: () => boolean
  /** 지금 기록의 식별자. 검색 실행·해제로 새 기록을 쌓으면 바뀐다 */
  historyEntryKey?: MaybeRefOrGetter<symbol | undefined>
  /** 검색어. 검색 실행·해제는 추천 갱신이다. 검색 중에는 이 카드를 부르지 않는다(검색어 반영은 09) */
  q?: MaybeRefOrGetter<string | undefined>
} = {}) {
  const auth = useAuthStore()
  const queryClient = useQueryClient()
  const queryKey = recommendationKeys.aiCard()
  const route = useRoute()
  const pagePath = route.path

  const search = computed(() => toValue(q) || undefined)
  const cachedEntryKey = () =>
    queryClient.getQueryCache().find({ queryKey, exact: true })?.meta?.historyEntryKey

  // 그 기록에서 지금과 같은 로그인 상태로 받은 카드가 아니면 버리고 새로 받는다.
  // 같은 세대로 로그인이 복원되면(다른 탭 알림 뒤 재발급) 화면 밖의 카드는 인증 동기화가 다시 부르지 않으므로 여기서 거른다.
  // 검색 중에는 카드를 부르지 않으므로 손대지 않는다. 검색 전 기록의 카드를 남겨야 뒤로가기로 돌아왔을 때 복원한다
  function keepOnlyIfSameEntry(restoring: boolean) {
    if (search.value !== undefined) return
    const entryKey = toValue(historyEntryKey)
    const isSameEntry = !!entryKey && cachedEntryKey() === entryKey
    const cached = queryClient.getQueryData<FetchedCard>(queryKey)
    if (!(restoring && isSameEntry && cached?.isLoggedIn === auth.isLoggedIn)) {
      queryClient.removeQueries({ queryKey, exact: true })
    }
  }
  keepOnlyIfSameEntry(restore)
  // 카드를 받은 기록. 검색 중에는 남겨 둔 카드의 기록을 그대로 둔다
  const historyKey = shallowRef(
    search.value === undefined ? toValue(historyEntryKey) : cachedEntryKey(),
  )
  // 검색 실행·해제는 같은 화면에서 새 기록을 쌓는 추천 갱신이다. 기록 사이의 뒤로·앞으로가기만 그 기록의 카드를 쓴다.
  // 기록 식별자가 아니라 검색어를 지켜본다. 상세로 떠날 때도 주소가 먼저 바뀌어 식별자가 바뀌기 때문이다.
  // 같은 이유로 다른 화면으로 떠나며 검색어가 사라진 것은 검색 해제가 아니다.
  // 쿼리가 다시 켜지기 전에 지워야 해서 sync로 둔다
  watch(
    search,
    () => {
      if (search.value !== undefined || route.path !== pagePath) return
      keepOnlyIfSameEntry(isRestoring?.() ?? false)
      historyKey.value = toValue(historyEntryKey)
    },
    { flush: 'sync' },
  )

  const query = useQuery({
    queryKey,
    enabled: computed(() => search.value === undefined),
    meta: computed(() => ({ historyEntryKey: historyKey.value })),
    // 응답에 요청할 때의 로그인 상태를 함께 남긴다. 나중에 로그인 상태가 바뀌어도 이 값은 바뀌지 않는다
    queryFn: async ({ signal }): Promise<FetchedCard> => {
      if (auth.isLoggedIn) {
        return { card: await fetchAiRecommendationCard({}, signal), isLoggedIn: true }
      }
      const input = guestCardInput(readGuestResult())
      try {
        return { card: await fetchAiRecommendationCard(input, signal), isLoggedIn: false }
      } catch (error) {
        // 탭의 결과를 서버가 받지 않으면(허용 값이 바뀐 옛 결과 등) 다시 시도해도 같다. 결과가 없는 것으로 보고 테스트 안내를 받는다
        const rejected = error instanceof ApiError && error.code === 'INVALID_INPUT'
        if (rejected && Object.keys(input).length > 0) {
          return { card: await fetchAiRecommendationCard({}, signal), isLoggedIn: false }
        }
        throw error
      }
    },
    // 다시 마운트되거나 다른 탭을 보고 돌아온 것만으로 카드를 바꾸지 않는다
    refetchOnMount: false,
    staleTime: Number.POSITIVE_INFINITY,
    gcTime: Number.POSITIVE_INFINITY,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  })

  // 유형이 들어간 표시를 누르면 회원은 결과 다시 보기, 비회원은 탭의 결과 페이지를 연다 (MVP-L05, routes.md)
  const resultPath = computed(() =>
    auth.isLoggedIn ? '/test/result?view=account' : '/test/result',
  )
  // 다른 로그인 상태로 받은 카드는 새 인증으로 다시 받는 동안에도 보여 주지 않는다
  const current = computed(() =>
    query.data.value?.isLoggedIn === auth.isLoggedIn ? query.data.value.card : undefined,
  )
  const view = computed(() => (current.value ? aiRecommendationCardView(current.value) : null))

  return {
    view,
    resultPath,
    isPending: computed(() => current.value === undefined && !query.isError.value),
    isError: computed(() => query.isError.value),
    /** 실패한 카드만 다시 부른다 */
    retry: () => query.refetch(),
    /** 새 종가 '새로 보기'. 목록과 함께 카드도 처음부터 다시 부른다 */
    refresh: () => query.refetch(),
  }
}
