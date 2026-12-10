import { computed, type ComputedRef } from 'vue'
import { useRoute, useRouter, type RouteLocationNormalized, type Router } from 'vue-router'

/** 라우터마다 지금 이동이 브라우저 뒤로·앞으로가기였는지 */
const restoring = new WeakMap<Router, () => boolean>()
const entries = new WeakMap<Router, () => symbol>()

/**
 * 뒤로·앞으로가기(history 복원)로 온 이동인지 기록한다. 앱 라우터에 한 번 건다.
 * 라우터 history의 listen은 popstate(뒤로·앞으로가기)에만 불린다. 링크·주소 입력·새로고침·redirect는 복원이 아니다
 */
export function trackHistoryRestore(router: Router) {
  if (restoring.has(router)) return
  let popped = false
  let restored = false
  const popNavigations = new WeakMap<RouteLocationNormalized, number>()
  let historyRevision = 0
  const history = router.options.history
  const keys = new Map([[0, Symbol()]])
  let position = 0
  const push = history.push.bind(history)
  history.push = (...args) => {
    push(...args)
    historyRevision++
    for (const key of keys.keys()) if (key > position) keys.delete(key)
    keys.set(++position, Symbol())
  }
  // replace는 같은 기록이므로 식별자를 유지한다. 정렬 변경 뒤에도 같은 기록을 복원한다.
  entries.set(router, () => keys.get(position)!)
  // 실패한 pop 이동은 Router가 listen을 부르지 않고 되돌릴 수 있다.
  // 상대 위치를 더는 신뢰할 수 없으므로 모든 옛 식별자를 버려 캐시 복원을 막는다.
  const invalidateEntries = () => {
    keys.clear()
    keys.set(position, Symbol())
    popped = false
    restored = false
  }
  history.listen((_to, _from, { delta }) => {
    // 네이티브 해시 이동처럼 delta=0인 기록은 이전 기록과 구분할 수 없다.
    // 이전 기록의 캐시를 공유하지 않도록 기존 식별자를 무효화한다.
    if (delta === 0) invalidateEntries()
    historyRevision++
    position += delta
    if (!keys.has(position)) keys.set(position, Symbol())
    popped = true
  })
  router.beforeEach((to) => {
    restored = popped
    if (popped) popNavigations.set(to, historyRevision)
    popped = false
  })
  // 실패가 늦게 도착해도 그 이동이 실제 pop이었을 때만 기존 식별자를 버린다.
  // 아직 history를 바꾸지 않은 push·replace의 취소는 현재 방문에 영향을 주지 않는다.
  router.onError((_error, to) => {
    if (popNavigations.get(to) === historyRevision) invalidateEntries()
    popNavigations.delete(to)
  })
  router.afterEach((to, _from, failure) => {
    if (failure && popNavigations.get(to) === historyRevision) invalidateEntries()
    popNavigations.delete(to)
  })
  restoring.set(router, () => restored)
}

/** 같은 URL로 여러 번 들어온 기록도 구분한다. 메모리 history에서도 동작한다. */
export function useHistoryEntryKey(): symbol | undefined {
  return entries.get(useRouter())?.()
}

/**
 * 화면을 다시 만들지 않고 같은 화면 안에서 새 기록을 쌓을 때(검색처럼 쿼리만 바꾸는 push) 쓰는
 * 지금 기록의 식별자. 주소가 바뀔 때마다 다시 읽는다. replace는 같은 기록이라 식별자가 그대로다.
 */
export function useCurrentHistoryEntryKey(): ComputedRef<symbol | undefined> {
  const read = entries.get(useRouter())
  const route = useRoute()
  return computed(() => {
    void route.fullPath
    return read?.()
  })
}

/**
 * 지금 화면이 뒤로·앞으로가기로 돌아온 것인지 (MVP-L01·L02·L06·L08 공통: 화면 유지와 갱신).
 * 화면 setup에서 한 번 읽는다. 다음 이동이 시작되면 값이 바뀐다
 */
export function useHistoryRestore(): boolean {
  return restoring.get(useRouter())?.() ?? false
}

/**
 * 같은 화면 안에서 주소만 바뀔 때(검색 기록 사이의 뒤로·앞으로가기) 그 이동이 복원인지 읽는 함수.
 * 화면 setup에서 한 번 받고, 주소가 바뀔 때 부른다
 */
export function useHistoryRestoreReader(): () => boolean {
  const read = restoring.get(useRouter())
  return () => read?.() ?? false
}
