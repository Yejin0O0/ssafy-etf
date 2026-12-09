import type { RouterScrollBehavior } from 'vue-router'

/**
 * 뒤로·앞으로가기면 그 기록의 스크롤 위치를 복원하고, 새로 이동하면 맨 위에서 시작한다.
 * 일반 목록은 뒤로가기 때 불러온 페이지를 캐시에서 바로 그려 스크롤 위치까지 돌아온다
 * (MVP-L01·L02·L06·L08 공통: 화면 유지와 갱신). 같은 화면에서 쿼리만 바뀌면(정렬·페이지 번호) 옮기지 않는다
 */
export const scrollBehavior: RouterScrollBehavior = (to, from, savedPosition) => {
  if (savedPosition) return savedPosition
  if (to.path === from.path) return false
  return { top: 0 }
}
