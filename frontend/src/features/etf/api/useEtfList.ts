import { computed, shallowRef, toValue, watch, type MaybeRefOrGetter } from 'vue'
import { useInfiniteQuery, useQueryClient, type InfiniteData } from '@tanstack/vue-query'
import { ApiError } from '@/shared/api'
import type { EtfListResponse, EtfListSort, SearchConditionKey } from '../types'
import { mergeEtfListPages } from '../etfListPages'
import { ETF_LIST_SIZE, fetchEtfList } from './etfApi'
import { etfKeys } from './etfKeys'

/** 다음 페이지는 첫 페이지의 기준일과 해석 키를 이어서 보낸다 */
type PageParam = { page: number; baseDate?: string | null; interpretationKey?: string }

/**
 * 일반 목록 (MVP-L01·L02·L08). 무한 스크롤로 다음 페이지를 이어 붙인다.
 * 다음 페이지는 같은 조회의 연속이라 첫 페이지의 기준일을 함께 보낸다 (API 규약 기준일 확인)
 *
 * 목록 갱신(목록에 새로 들어올 때·정렬 변경·'새로 보기')은 불러온 페이지를 버리고 첫 페이지부터 조회한다.
 * 뒤로·앞으로가기(`restore`)는 캐시에 남은 페이지·기준일을 그대로 쓰고 다시 조회하지 않는다.
 * 캐시에 없으면 URL의 정렬로 첫 페이지부터 조회한다 (MVP-L01·L02·L06·L08 공통: 화면 유지와 갱신)
 */
export function useEtfList(
  sort: MaybeRefOrGetter<EtfListSort>,
  {
    restore = false,
    isRestoring,
    historyEntryKey,
    q,
    drop,
    interpretationKey,
  }: {
    restore?: boolean
    /** 같은 화면에서 주소가 바뀐 이동이 뒤로·앞으로가기인지. 검색 기록 사이를 오갈 때 쓴다 */
    isRestoring?: () => boolean
    /** 지금 기록의 식별자. 같은 화면에서 검색으로 새 기록을 쌓으면 바뀐다 */
    historyEntryKey?: MaybeRefOrGetter<symbol | undefined>
    /** 검색어. 있으면 그 검색어로 좁힌 목록을 조회한다 (MVP-S02) */
    q?: MaybeRefOrGetter<string | undefined>
    /** 자연어 검색에서 뺀 조건(URL `drop`). 검색어가 있을 때만 쓴다 (MVP-L10) */
    drop?: MaybeRefOrGetter<readonly SearchConditionKey[]>
    /**
     * 첫 페이지 요청에 실을 해석 키. 같은 검색어의 후속 요청(칩 ✕·정렬 변경)이면 이전 응답의 키, 새 검색이면 없다.
     * 조회할 때 읽는다. 다음 페이지는 첫 페이지 응답의 키를 쓴다 (MVP-L10)
     */
    interpretationKey?: () => string | undefined
  } = {},
) {
  const queryClient = useQueryClient()
  const search = computed(() => toValue(q) || undefined)
  const dropped = computed(() => (search.value ? (toValue(drop) ?? []) : []))
  const queryKey = computed(() =>
    etfKeys.list(toValue(sort), ETF_LIST_SIZE, search.value, dropped.value),
  )
  if (!restore) queryClient.removeQueries({ queryKey: etfKeys.lists() })
  else {
    const cached = queryClient.getQueryCache().find({ queryKey: queryKey.value, exact: true })
    const entryKey = toValue(historyEntryKey)
    if (!entryKey || cached?.meta?.historyEntryKey !== entryKey) {
      queryClient.removeQueries({ queryKey: queryKey.value, exact: true })
    }
  }
  // 조회가 만들어질 때의 기록 식별자. 같은 기록 안에서 주소만 바뀌어도(해시) 바꾸지 않는다
  const historyKey = shallowRef(toValue(historyEntryKey))
  // 정렬·검색어를 바꾸면 그 키로 전에 불러 둔 페이지를 버린다. 쿼리가 새 키를 보기 전에 지워야 해서 sync로 둔다.
  // 검색은 새 기록을 쌓으므로 새 키의 조회에는 지금 기록의 식별자를 남긴다
  // 마지막으로 보인 성공 페이지와 그 검색어. 칩 ✕·정렬 변경의 첫 페이지가 해석 바뀜(409)이면 이 화면을 그대로 둔다 (MVP-L10).
  // 바뀌기 전 키가 받은 것이 없으면(앞선 409) 그 전 화면을 그대로 두어, 409가 이어져도 마지막 화면이 남는다
  const previous = shallowRef<{
    q: string | undefined
    data: InfiniteData<EtfListResponse, PageParam>
  }>()
  watch(
    queryKey,
    (key, oldKey) => {
      const shown = queryClient.getQueryData<InfiniteData<EtfListResponse, PageParam>>(oldKey)
      if (shown) previous.value = { q: oldKey[2].q ?? undefined, data: shown }
      const entryKey = toValue(historyEntryKey)
      // 검색 기록 사이를 뒤로·앞으로가기로 오가면 그 기록에서 불러 둔 페이지를 그대로 쓴다
      const cached = queryClient.getQueryCache().find({ queryKey: key, exact: true })
      const isSameEntry = !!entryKey && cached?.meta?.historyEntryKey === entryKey
      if (!(isRestoring?.() && isSameEntry))
        queryClient.removeQueries({ queryKey: key, exact: true })
      historyKey.value = entryKey
    },
    { flush: 'sync' },
  )
  const query = useInfiniteQuery({
    queryKey,
    // 같은 세대의 로그인 복원으로도 사용자가 보고 있던 기준일을 바꾸지 않는다.
    meta: computed(() => ({ historyEntryKey: historyKey.value, refetchOnAuthRestore: false })),
    queryFn: async ({ pageParam, signal }) => {
      const page = await fetchEtfList(
        {
          ...pageParam,
          baseDate: pageParam.baseDate ?? undefined,
          size: ETF_LIST_SIZE,
          sort: toValue(sort),
          q: search.value,
          drop: [...dropped.value],
          interpretationKey:
            pageParam.page > 0 ? pageParam.interpretationKey : interpretationKey?.(),
        },
        signal,
      )
      // null(첫 종가 미공개)은 요청 파라미터로 보낼 수 없어 응답 기준일도 비교한다.
      // 첫 공개 전후의 페이지를 섞지 않고 기존 목록과 '새로 보기' 안내를 유지한다.
      if (pageParam.page > 0 && page.baseDate !== pageParam.baseDate) {
        throw new ApiError(409, 'ETF_LIST_BASE_DATE_CHANGED', [])
      }
      return page
    },
    initialPageParam: { page: 0 } as PageParam,
    getNextPageParam: (lastPage, pages): PageParam | undefined =>
      lastPage.page.hasNext
        ? {
            page: lastPage.page.number + 1,
            baseDate: pages[0]?.baseDate ?? null,
            interpretationKey: pages[0]?.searchInterpretation?.interpretationKey,
          }
        : undefined,
    // 뒤로가기로 다시 마운트되거나 다른 탭을 보고 돌아온 것만으로 보이는 목록을 바꾸지 않는다.
    // 새 종가로 바꿀지는 사용자가 정한다('새로 보기'). 데이터가 없을 때의 첫 조회는 그대로 한다
    refetchOnMount: false,
    // 검색 기록 사이를 오가며 남겨 둔 키로 돌아와도 다시 조회하지 않는다.
    // 새로 조회할 때(목록 갱신·정렬·검색 변경·'새로 보기')는 캐시를 지우거나 초기화하므로 오래됨 판단에 기대지 않는다
    staleTime: Number.POSITIVE_INFINITY,
    // 상세에 오래 머물다 돌아와도 뒤로가기 스냅샷이 남아 있게 한다. 목록에 새로 들어올 때와
    // 계정이 바뀔 때 캐시를 지우므로 쌓이지 않는다 (정렬 네 가지까지)
    gcTime: Number.POSITIVE_INFINITY,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  })

  /**
   * 같은 검색어의 후속 요청(다음 페이지·칩 ✕·정렬 변경) 사이 자연어 검색의 해석이 바뀌었다.
   * 보이는 목록은 두고 '검색 결과가 바뀌었어요 · 새로 보기'를 띄운다 (MVP-L10)
   */
  const interpretationChanged = computed(
    () =>
      query.error.value instanceof ApiError &&
      query.error.value.code === 'ETF_SEARCH_INTERPRETATION_CHANGED',
  )
  // 보여 줄 페이지. 칩 ✕·정렬 변경의 첫 페이지가 해석 바뀜으로 오지 않으면 바뀌기 전 화면(목록·해석)을 한 덩어리로 둔다
  const pages = computed(() => {
    if (query.data.value) return query.data.value.pages
    const shown = previous.value
    if (!interpretationChanged.value || !shown || shown.q !== search.value) return undefined
    return shown.data.pages
  })
  const items = computed(() => mergeEtfListPages(pages.value ?? []))
  const baseDate = computed(() => pages.value?.[0]?.baseDate ?? null)
  /** 조건에 맞는 ETF 전체 개수. 검색 중 목록 상단의 'N개'에 쓴다 (MVP-S02) */
  const totalCount = computed(() => pages.value?.[0]?.page.totalCount ?? null)
  /** 자연어 검색이면 서버의 해석(칩·키). 종목 검색이거나 검색어가 없으면 null (MVP-L10) */
  const searchInterpretation = computed(() => pages.value?.[0]?.searchInterpretation ?? null)
  /** 지금 다음 페이지를 불러와도 되는지. 조회 중이거나 실패한 뒤에는 저절로 더 부르지 않는다 */
  const canLoadMore = computed(
    () => query.hasNextPage.value && !query.isFetching.value && !query.isError.value,
  )

  /** 다음 페이지를 받는 사이 새 종가가 공개됐다. 보이는 목록은 두고 '새로 보기'를 띄운다 */
  const baseDateChanged = computed(
    () =>
      query.error.value instanceof ApiError &&
      query.error.value.code === 'ETF_LIST_BASE_DATE_CHANGED',
  )

  /** 다음 페이지를 받지 못했다(기준일·해석 바뀜 말고). 보이는 목록은 두고 다시 시도를 띄운다 */
  const loadMoreFailed = computed(
    () =>
      query.isFetchNextPageError.value && !baseDateChanged.value && !interpretationChanged.value,
  )

  return {
    items,
    baseDate,
    totalCount,
    isPending: query.isPending,
    /** 보여줄 목록이 없을 때만 오류 화면을 띄운다. 이미 보이는 목록은 실패해도 오류 화면으로 바꾸지 않는다 */
    isError: computed(() => query.isError.value && items.value.length === 0),
    hasNextPage: query.hasNextPage,
    isFetchingNextPage: query.isFetchingNextPage,
    canLoadMore,
    loadMore: () => {
      if (canLoadMore.value) void query.fetchNextPage()
    },
    searchInterpretation,
    baseDateChanged,
    interpretationChanged,
    loadMoreFailed,
    retryLoadMore: () => void query.fetchNextPage(),
    retry: () => void query.refetch(),
    /** '새로 보기'. 불러온 페이지를 버리고 첫 페이지부터 기준일 없이 다시 조회한다 (목록 갱신) */
    reload: () => void queryClient.resetQueries({ queryKey: queryKey.value, exact: true }),
  }
}
