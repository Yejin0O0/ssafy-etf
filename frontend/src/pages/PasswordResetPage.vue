<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { PASSWORD_RESET_DONE, PasswordResetForm } from '@/features/auth'
import AppLayout from '@/shared/components/AppLayout.vue'

const router = useRouter()
const route = useRoute()
const NAV = [{ to: '/community', label: '커뮤니티' }]

const token = computed(() =>
  typeof route.query.token === 'string' && route.query.token ? route.query.token : undefined,
)

// 자동 로그인 없이 로그인 화면으로 가서 '새 비밀번호로 로그인해 주세요'를 띄운다 (MVP-A04)
function onReset() {
  router.replace({ path: '/login', query: { notice: PASSWORD_RESET_DONE } })
}
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <div class="mx-auto grid w-full max-w-md gap-6">
      <h1 class="text-24 font-black tracking-tighter text-ink desktop:text-30">비밀번호 재설정</h1>
      <!-- 같은 탭에서 다른 링크를 열면 폼 상태(만료 안내 등)를 새로 시작한다 -->
      <PasswordResetForm :key="token" :token="token" @reset="onReset" />
    </div>
  </AppLayout>
</template>
