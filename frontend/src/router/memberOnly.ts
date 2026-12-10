import type { RouteLocationGeneric } from 'vue-router'

type Destination = Pick<RouteLocationGeneric, 'name' | 'meta' | 'query'>

/** 커뮤니티 팔로잉 탭. 같은 화면이지만 회원 화면으로 다룬다 (MVP-C20, 화면 주소 표) */
export function isFollowingTab(to: Destination): boolean {
  return to.name === 'community' && to.query.tab === 'following'
}

/**
 * 비회원이면 로그인 화면으로 보내는 회원 화면인가.
 * 로그인 화면 닫기가 이 화면으로 돌아가면 다시 로그인 화면으로 오므로 랜딩으로 보낸다 (화면 주소 표 공통 규칙)
 */
export function isMemberOnly(to: Destination): boolean {
  return to.meta.requiresAuth === true || isFollowingTab(to)
}
