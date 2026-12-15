<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import AppAccountMenu from '@/shared/components/AppAccountMenu.vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import { useMyInfo } from '../api/useWithdrawal'
import { useLogout } from '../api/useLogout'
import { authPagePath } from '../composables/returnTo'
import { useAuthStore } from '../stores/useAuthStore'

/**
 * 전역 헤더 오른쪽 끝의 계정 영역 (MVP-H03).
 * 비회원은 지금 화면을 돌아갈 곳으로 담은 로그인 버튼(MVP-A03), 회원은 닉네임 메뉴를 본다.
 * 닉네임을 아직 모르면(조회 중·실패) 로그인 버튼으로 되돌리지 않고 내 정보로 가는 아이콘을 둔다.
 */
const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const info = useMyInfo()
const logout = useLogout()

// 로그인·가입 화면 주소는 authPagePath가 돌아갈 곳으로 넘기지 않는다
const loginPath = computed(() => authPagePath('/login', route.fullPath))
const nickname = computed(() => info.data.value?.nickname)
const MENU = [{ label: '내 정보', to: '/me' }]
</script>

<template>
  <template v-if="auth.isLoggedIn">
    <AppAccountMenu v-if="nickname" :nickname="nickname" :items="MENU" @logout="logout.mutate()" />
    <RouterLink
      v-else
      to="/me"
      aria-label="내 정보"
      class="inline-flex size-9 items-center justify-center rounded-full border border-line bg-surface text-ink-label hover:border-brand-line hover:text-brand focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
    >
      <svg aria-hidden="true" viewBox="0 0 20 20" class="size-5">
        <circle cx="10" cy="7" r="3.2" fill="none" stroke="currentColor" stroke-width="1.6" />
        <path
          d="M3.8 17c.9-3.2 3.3-4.8 6.2-4.8s5.3 1.6 6.2 4.8"
          fill="none"
          stroke="currentColor"
          stroke-width="1.6"
          stroke-linecap="round"
        />
      </svg>
    </RouterLink>
  </template>
  <!-- 링크는 Space로 눌리지 않으므로 버튼처럼 Space에도 이동한다 -->
  <BaseButton
    v-else
    :to="loginPath"
    variant="secondary"
    size="sm"
    @keydown.space.prevent="router.push(loginPath)"
    >로그인</BaseButton
  >
</template>
