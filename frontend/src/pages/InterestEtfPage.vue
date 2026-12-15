<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

import { authPagePath } from '@/features/auth'
import { InterestEtfList, useInterestEtfPage } from '@/features/interest-etf'
import AppLayout from '@/shared/components/AppLayout.vue'

const NAV = [
  { to: '/etfs', label: 'ETF 목록' },
  { to: '/community', label: '커뮤니티' },
]

// 회원 전용 화면이다. 비회원은 라우터가 로그인 화면으로 보낸다 (MVP-W03)
const page = useInterestEtfPage()
const route = useRoute()
const loginPath = computed(() =>
  page.needsLogin.value ? authPagePath('/login', route.fullPath) : undefined,
)
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <h1 class="mb-4 text-24 font-black text-ink">관심 ETF</h1>
    <InterestEtfList
      :items="page.items.value"
      :login-path="loginPath"
      :base-date="page.baseDate.value"
      :is-pending="page.isPending.value"
      :is-error="page.isError.value"
      @retry="page.retry()"
      @remove="page.remove"
    />
  </AppLayout>
</template>
