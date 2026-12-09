import { useRouter, type Router } from 'vue-router'

/** 라우터마다 지금 이동이 브라우저 뒤로·앞으로가기였는지 */
const restoring = new WeakMap<Router, () => boolean>()

/**
 * 뒤로·앞으로가기(history 복원)로 온 이동인지 기록한다. 앱 라우터에 한 번 건다.
 * 라우터 history의 listen은 popstate(뒤로·앞으로가기)에만 불린다. 링크·주소 입력·새로고침·redirect는 복원이 아니다
 */
export function trackHistoryRestore(router: Router) {
  let popped = false
  let restored = false
  router.options.history.listen(() => {
    popped = true
  })
  router.beforeEach(() => {
    restored = popped
    popped = false
  })
  restoring.set(router, () => restored)
}

/**
 * 지금 화면이 뒤로·앞으로가기로 돌아온 것인지 (MVP-L01·L02·L06·L08 공통: 화면 유지와 갱신).
 * 화면 setup에서 한 번 읽는다. 다음 이동이 시작되면 값이 바뀐다
 */
export function useHistoryRestore(): boolean {
  return restoring.get(useRouter())?.() ?? false
}
