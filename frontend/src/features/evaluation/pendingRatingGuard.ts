import type { Router } from 'vue-router'

import { useAuthStore } from '@/features/auth'
import {
  clearPendingRating,
  peekPendingRatingStamp,
  peekPendingRatingTicker,
} from './pendingRatingStorage'

/** 로그인·가입 흐름의 화면. 이 화면들 사이를 오가는 동안은 비회원이 고른 평가 선택을 유지한다 */
const AUTH_PATHS = new Set([
  '/login',
  '/signup',
  '/signup/kakao',
  '/auth/callback',
  '/password/forgot',
  '/password/reset',
])

/**
 * 비회원이 고른 평가 선택(#239)을 로그인을 마친 경우에만 남긴다. 앱 라우터에 한 번 건다.
 * 인증 화면이 아닌 화면에 도착했을 때, 로그인한 상태로 그 ETF의 상세에 온 경우만 남겨 상세 화면이 반영하게 하고
 * 그 밖(비회원으로 도착, 다른 화면, 다른 ETF)은 로그인을 취소한 것으로 보고 지운다.
 * 카카오에서 돌아와 앱이 새로 뜨면 인증 복원 중에는 비회원으로 보이므로, 복원이 끝난 뒤에 판단한다.
 */
export function guardPendingRating(router: Router) {
  router.afterEach((to, _from, failure) => {
    if (failure || AUTH_PATHS.has(to.path)) return
    const ticker = peekPendingRatingTicker()
    if (ticker === null) return
    if (to.name !== 'etf-detail' || to.params.ticker !== ticker) {
      clearPendingRating()
      return
    }
    const auth = useAuthStore()
    const stamp = peekPendingRatingStamp()
    void auth.whenRestored().then(() => {
      // 기다리기 전에 본 선택이 그대로일 때만 지운다. 그사이 다른 화면으로 옮겼으면 그 도착에서 이미 판단했고,
      // 새로 저장한 선택(로그인 화면으로 이동을 요청한 직후라 아직 이 화면일 수 있다)은 새 로그인 시도의 것이라 남긴다
      if (
        !auth.isLoggedIn &&
        router.currentRoute.value === to &&
        peekPendingRatingStamp() === stamp
      ) {
        clearPendingRating()
      }
    })
  })
}
