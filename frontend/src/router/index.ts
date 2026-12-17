import { createRouter, createWebHistory } from 'vue-router'

import { authPagePath, useAuthStore } from '@/features/auth'
import { guardPendingRating } from '@/features/evaluation'
import { trackHistoryRestore } from '@/shared/composables/useHistoryRestore'

import { isFollowingTab } from './memberOnly'
import { scrollBehavior } from './scrollBehavior'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior,
  routes: [
    {
      // ETF 목록. 검색·정렬은 같은 화면의 쿼리로 붙는다. /는 랜딩, 목록은 /etfs다 (PR #61, ADR 0032)
      path: '/etfs',
      name: 'etf-list',
      component: () => import('@/pages/EtfListPage.vue'),
    },
    {
      // ETF 상세. 링크로 바로 들어올 수 있고 비회원도 본다 (MVP-D01)
      path: '/etf/:ticker',
      name: 'etf-detail',
      component: () => import('@/pages/EtfDetailPage.vue'),
    },
    {
      // ETF 비교. 담긴 ETF의 원본은 주소 ?codes= 하나이고 비회원도 쓴다 (CMP-01)
      path: '/compare',
      name: 'compare',
      component: () => import('@/pages/ComparePage.vue'),
    },
    {
      // 홈 랜딩. 로그인·비회원이 같은 화면을 본다 (MVP-H01, ADR 0032)
      path: '/',
      name: 'home',
      component: () => import('@/pages/HomePage.vue'),
    },
    {
      // 투자 스타일 테스트 (MVP-T01~T04)
      path: '/test',
      name: 'risk-profile-test',
      component: () => import('@/pages/RiskProfileTestPage.vue'),
    },
    {
      // 테스트 결과 (MVP-T05·T06). 회원이면 계정 결과를, 아니면 탭의 결과를 고르므로 로그인 복원을 기다린다
      path: '/test/result',
      name: 'risk-profile-result',
      meta: { waitForAuth: true },
      component: () => import('@/pages/RiskProfileResultPage.vue'),
    },
    {
      // 공유 화면 (MVP-T09). 공유 링크 /share/{code}는 BE가 OG 메타를 준 뒤 이 주소로 넘긴다.
      // 유형 코드가 없으면 시작 화면이다
      path: '/test/shared/:code',
      name: 'risk-profile-shared',
      component: () => import('@/pages/RiskProfileSharedPage.vue'),
    },
    { path: '/test/shared', redirect: '/test' },
    {
      // 회원 전용. 비회원이면 이 주소를 돌아갈 곳으로 두고 로그인 화면으로 보낸다 (MVP-A05, 화면 주소 표).
      // requiresAuth는 로그인 화면 닫기가 비회원을 이 화면으로 되돌려 보내지 않게 하는 표시다
      path: '/me',
      name: 'my-info',
      meta: { waitForAuth: true, requiresAuth: true },
      component: () => import('@/pages/MyInfoPage.vue'),
      beforeEnter: (to) => (useAuthStore().isLoggedIn ? true : authPagePath('/login', to.fullPath)),
    },
    {
      // 관심 ETF 페이지. 회원 전용이고, 비회원은 로그인 뒤 이 주소로 돌아온다 (MVP-W03, 화면 주소 표).
      // 진입점은 아직 없어 주소로만 들어온다 (MVP-W04)
      path: '/interest-etfs',
      name: 'interest-etfs',
      meta: { waitForAuth: true, requiresAuth: true },
      component: () => import('@/pages/InterestEtfPage.vue'),
      beforeEnter: (to) => (useAuthStore().isLoggedIn ? true : authPagePath('/login', to.fullPath)),
    },
    {
      path: '/login',
      name: 'login',
      meta: { waitForAuth: true },
      component: () => import('@/pages/LoginPage.vue'),
      beforeEnter: () => (useAuthStore().isLoggedIn ? '/etfs' : true),
    },
    {
      path: '/community',
      name: 'community',
      component: () => import('@/pages/CommunityPage.vue'),
    },
    {
      // 글쓰기는 회원 전용이다. 주소로 들어온 비회원은 이 주소를 돌아갈 곳으로 두고 로그인 화면으로 보낸다 (MVP-C03, 화면 주소 표).
      // 글 상세(:postId)보다 먼저 둔다
      path: '/community/new',
      name: 'community-new',
      meta: { waitForAuth: true, requiresAuth: true },
      component: () => import('@/pages/PostCreatePage.vue'),
      beforeEnter: (to) => (useAuthStore().isLoggedIn ? true : authPagePath('/login', to.fullPath)),
    },
    {
      path: '/community/:postId',
      name: 'community-post',
      component: () => import('@/pages/PostDetailPage.vue'),
    },
    {
      // 글 수정은 회원(작성자 본인) 전용이다. 비회원은 이 주소로 돌아오게 로그인 화면으로 보내고,
      // 본인이 아니면 수정 화면이 글 화면으로 보낸다 (MVP-C04, 화면 주소 표)
      path: '/community/:postId/edit',
      name: 'community-post-edit',
      meta: { waitForAuth: true, requiresAuth: true },
      component: () => import('@/pages/PostEditPage.vue'),
      beforeEnter: (to) => (useAuthStore().isLoggedIn ? true : authPagePath('/login', to.fullPath)),
    },
    {
      // 이미 로그인했으면 메인으로 보낸다 (화면 주소 표)
      path: '/signup',
      name: 'signup',
      meta: { waitForAuth: true },
      component: () => import('@/pages/SignupPage.vue'),
      beforeEnter: () => (useAuthStore().isLoggedIn ? '/etfs' : true),
    },
    {
      // 비밀번호 찾기·재설정은 공개 화면이다 (MVP-A04, 화면 주소 표)
      path: '/password/forgot',
      name: 'password-forgot',
      component: () => import('@/pages/PasswordForgotPage.vue'),
    },
    {
      // 메일 링크로 연다(?token=…). 재설정 뒤 /login으로 간다
      path: '/password/reset',
      name: 'password-reset',
      component: () => import('@/pages/PasswordResetPage.vue'),
    },
    {
      // 카카오 로그인 뒤 Access를 받는 화면 (인증 설계 04)
      path: '/auth/callback',
      name: 'auth-callback',
      component: () => import('@/pages/AuthCallbackPage.vue'),
    },
    {
      // 가입용 쿠키가 없으면 화면이 /login으로 보낸다 (화면 주소 표)
      path: '/signup/kakao',
      name: 'kakao-signup',
      meta: { waitForAuth: true },
      component: () => import('@/pages/KakaoSignupPage.vue'),
      beforeEnter: () => (useAuthStore().isLoggedIn ? '/etfs' : true),
    },
    {
      path: '/members/:memberId',
      name: 'member-page',
      meta: { waitForAuth: true },
      component: () => import('@/pages/MemberPage.vue'),
    },
    {
      // 팔로워·팔로잉 목록은 공개다 (MVP-C19, 화면 주소 표)
      path: '/members/:memberId/followers',
      name: 'member-followers',
      component: () => import('@/pages/FollowListPage.vue'),
      props: { kind: 'followers' },
    },
    {
      path: '/members/:memberId/following',
      name: 'member-following',
      component: () => import('@/pages/FollowListPage.vue'),
      props: { kind: 'following' },
    },
    // 도메인 라우트는 이 위에 추가한다. 이 줄은 항상 맨 끝에 둔다
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: () => import('@/pages/NotFoundPage.vue'),
    },
  ],
})

// 새로고침 뒤 로그인 복원이 끝나야 비회원 화면 가드(/login 등)와 회원 화면이 로그인 여부를 판단한다 (MVP-A02)
router.beforeEach((to) => {
  if (to.meta.waitForAuth || isFollowingTab(to)) return useAuthStore().whenRestored()
})

// 뒤로·앞으로가기로 온 화면인지 기록한다. 일반 목록이 스냅샷 복원과 목록 갱신을 가른다 (MVP-L01·L02·L06·L08 공통)
trackHistoryRestore(router)

// 로그인을 마치지 않고 인증 화면을 떠나면 비회원이 고른 평가 선택을 버린다 (MVP-D08 보충, MVP-A03)
guardPendingRating(router)

export default router
