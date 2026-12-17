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

/** 기록 식별자(symbol)는 조회 키에 넣을 수 없어 번호로 바꾼다. 같은 기록은 화면을 다시 만들어도 같은 번호다 */
const entryIds = new Map<symbol, number>()
let lastEntryId = 0
function entryId(entryKey: symbol | undefined): number {
  if (!entryKey) return 0
  if (!entryIds.has(entryKey)) entryIds.set(entryKey, ++lastEntryId)
  return entryIds.get(entryKey)!
}
/** 같은 기록으로 보는 새 식별자에 이전 식별자의 번호를 붙인다 */
function shareEntryId(entryKey: symbol | undefined, from: symbol | undefined) {
  if (entryKey) entryIds.set(entryKey, entryId(from))
}

/** 받은 카드와 요청할 때의 로그인 상태 */
type FetchedCard = { card: AiRecommendationCardResponse; isLoggedIn: boolean }

/**
 * AI 추천 카드 (MVP-L06). 추천 갱신(목록에 새로 들어올 때·새로고침·검색 실행·해제·'새로 보기')에만 다시 조회한다.
 * 정렬 변경은 카드를 바꾸지 않고, 뒤로·앞으로가기(`restore`)는 그 기록에서 받은 카드를 그대로 쓴다.
 * 관심 ETF 등록·삭제와 테스트 재응시는 다음 추천 갱신 때 반영된다.
 *
 * 검색 중에는 검색어를 실어 그 검색어에 맞는 ETF 안에서 고른 카드를 받는다(MVP-S02). 카드는 검색어마다 따로 남긴다.
 *
 * 회원은 서버가 계정의 테스트 결과와 관심 ETF를 읽고, 비회원은 같은 탭에 보관한 결과를 실어 보낸다.
 * 로그인 상태가 바뀌면 인증 동기화(syncQueriesWithAuth)가 카드를 지우고 새 인증 기준으로 다시 부른다.
 */
export function useAiRecommendationCard({
  restore = false,
  isRestoring,
  historyEntryKey,
  q,
  drop,
  interpretationKey,
}: {
  restore?: boolean
  /** 같은 화면에서 주소가 바뀐 이동이 뒤로·앞으로가기인지 */
  isRestoring?: () => boolean
  /** 지금 기록의 식별자. 검색 실행·해제로 새 기록을 쌓으면 바뀐다 */
  historyEntryKey?: MaybeRefOrGetter<symbol | undefined>
  /** 검색어. 검색 실행·해제는 추천 갱신이다 */
  q?: MaybeRefOrGetter<string | undefined>
  /** 자연어 검색에서 뺀 조건(URL `drop`). 칩 ✕는 새 기록을 쌓는 추천 갱신이다 (MVP-L10) */
  drop?: MaybeRefOrGetter<readonly string[]>
  /** 같은 검색어의 후속 요청(칩 ✕)에 실을 이전 목록 응답의 해석 키. 새 검색이면 없다. 조회할 때 읽는다 */
  interpretationKey?: () => string | undefined
} = {}) {
  const auth = useAuthStore()
  const queryClient = useQueryClient()
  const route = useRoute()
  const pagePath = route.path

  const searchOf = () => toValue(q) || undefined
  const dropOf = () => toValue(drop) ?? []
  // 이 화면에 있는 동안의 검색어와 카드를 받은 기록. 다른 화면으로 떠나며 주소가 바뀐 것은 검색 해제가 아니므로 따라가지 않는다
  const search = shallowRef(searchOf())
  const dropped = shallowRef(dropOf())
  const entry = shallowRef(toValue(historyEntryKey))
  // 카드는 기록마다 따로 남긴다. 같은 검색어로 다시 검색해도 이전 기록의 카드를 지우지 않아 뒤로가기로 그대로 복원한다
  const queryKey = computed(() =>
    recommendationKeys.aiCard(search.value, dropped.value, entryId(entry.value)),
  )

  // 그 기록에서 지금과 같은 로그인 상태로 받은 카드가 아니면 버리고 새로 받는다.
  // 같은 세대로 로그인이 복원되면(다른 탭 알림 뒤 재발급) 화면 밖의 카드는 인증 동기화가 다시 부르지 않으므로 여기서 거른다
  function keepOnlyIfRestored(
    key: readonly unknown[],
    entryKey: symbol | undefined,
    restoring: boolean,
  ) {
    const cached = queryClient.getQueryData<FetchedCard>(key)
    if (!(restoring && entryKey && cached?.isLoggedIn === auth.isLoggedIn)) {
      queryClient.removeQueries({ queryKey: key, exact: true })
    }
  }
  keepOnlyIfRestored(queryKey.value, entry.value, restore)
  // 검색 실행·해제는 같은 화면에서 새 기록을 쌓는 추천 갱신이다. 같은 검색어로 다시 검색해도(정렬을 바꾼 뒤) 새 기록이다.
  // 기록 사이의 뒤로·앞으로가기만 그 기록의 카드를 쓴다. 정렬 변경(replace)은 같은 기록이라 카드를 그대로 둔다.
  // 쿼리가 새 키로 옮겨 가기 전에 지워야 해서 sync로 두고, 검색어와 기록은 마지막에 바꾼다
  const withoutHash = () => route.fullPath.replace(/#.*$/, '')
  let seenPath = withoutHash()
  watch(
    () => route.fullPath,
    () => {
      if (route.path !== pagePath) return
      const path = withoutHash()
      const pathChanged = path !== seenPath
      seenPath = path
      const nextEntry = toValue(historyEntryKey)
      if (nextEntry === entry.value) return
      const restoring = isRestoring?.() ?? false
      // 앱이 쌓은 기록(검색 제출)은 해시만 빠진 같은 주소여도 새 기록이다. 해시 이동은 브라우저가 쌓는다
      if (pathChanged || !restoring) {
        const nextKey = recommendationKeys.aiCard(searchOf(), dropOf(), entryId(nextEntry))
        keepOnlyIfRestored(nextKey, nextEntry, restoring)
      } else {
        // 해시만 바뀐 이동(본문 바로가기)은 추천 갱신이 아니다. 이전 기록을 믿을 수 없어 식별자가 새로 생기면
        // 새 기록이 지금 카드의 기록 번호를 같이 쓰게 한다. 조회 키가 그대로라 받는 중인 카드도 끊기지 않고,
        // 그 뒤 정렬만 바꾸거나 상세에서 돌아와도 이 카드를 그대로 쓴다
        shareEntryId(nextEntry, entry.value)
      }
      entry.value = nextEntry
      dropped.value = dropOf()
      search.value = searchOf()
    },
    { flush: 'sync' },
  )

  const query = useQuery({
    queryKey,
    // 응답에 요청할 때의 로그인 상태를 함께 남긴다. 나중에 로그인 상태가 바뀌어도 이 값은 바뀌지 않는다
    queryFn: async ({ queryKey: [, , keyword, droppedKeys], signal }): Promise<FetchedCard> => {
      const key = keyword ? interpretationKey?.() : undefined
      const searchInput = keyword
        ? {
            q: keyword,
            ...(droppedKeys.length > 0 ? { drop: [...droppedKeys] } : {}),
            ...(key ? { interpretationKey: key } : {}),
          }
        : {}
      if (auth.isLoggedIn) {
        return { card: await fetchAiRecommendationCard(searchInput, signal), isLoggedIn: true }
      }
      const input = guestCardInput(readGuestResult())
      try {
        const card = await fetchAiRecommendationCard({ ...input, ...searchInput }, signal)
        return { card, isLoggedIn: false }
      } catch (error) {
        // 탭의 결과를 서버가 받지 않으면(허용 값이 바뀐 옛 결과 등) 다시 시도해도 같다. 결과가 없는 것으로 보고 테스트 안내를 받는다
        const rejected = error instanceof ApiError && error.code === 'INVALID_INPUT'
        if (rejected && Object.keys(input).length > 0) {
          return { card: await fetchAiRecommendationCard(searchInput, signal), isLoggedIn: false }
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
    /** 칩 ✕로 다시 고르는 사이 자연어 검색의 해석이 바뀌었다(409). 다시 시도 대신 키 없이 새로 검색해야 한다 (MVP-L10) */
    interpretationChanged: computed(
      () =>
        query.error.value instanceof ApiError &&
        query.error.value.code === 'ETF_SEARCH_INTERPRETATION_CHANGED',
    ),
    /** 실패한 카드만 다시 부른다 */
    retry: () => query.refetch(),
    /** 새 종가 '새로 보기'. 목록과 함께 카드도 처음부터 다시 부른다 */
    refresh: () => query.refetch(),
  }
}
