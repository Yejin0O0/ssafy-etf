import { createRouter, createWebHistory } from 'vue-router'

import { useAuthStore } from '@/features/auth'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      // 홈이 곧 ETF 목록이다. 검색·정렬은 같은 화면의 쿼리로 붙는다 (화면 주소 표)
      path: '/',
      name: 'etf-list',
      component: () => import('@/pages/EtfListPage.vue'),
    },
    {
      path: '/me',
      name: 'my-info',
      component: () => import('@/pages/MyInfoPage.vue'),
    },
    {
      path: '/login',
      name: 'login',
      component: () => import('@/pages/LoginPage.vue'),
      beforeEnter: () => (useAuthStore().isLoggedIn ? '/' : true),
    },
    {
      path: '/community',
      name: 'community',
      component: () => import('@/pages/CommunityPage.vue'),
    },
    {
      path: '/community/:postId',
      name: 'community-post',
      component: () => import('@/pages/PostDetailPage.vue'),
    },
    {
      // 이미 로그인했으면 메인으로 보낸다 (화면 주소 표)
      path: '/signup',
      name: 'signup',
      component: () => import('@/pages/SignupPage.vue'),
      beforeEnter: () => (useAuthStore().isLoggedIn ? '/' : true),
    },
    {
      path: '/members/:memberId',
      name: 'member-page',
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

export default router
