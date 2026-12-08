<script setup lang="ts">
import { ref } from 'vue'
import { useAuthStore, useMyInfo, WithdrawalPanel } from '@/features/auth'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'

const auth = useAuthStore()
const info = useMyInfo()
const completed = ref(false)
const NAV = [{ to: '/community', label: '커뮤니티' }]
</script>
<template>
  <AppLayout :nav="NAV" tone="page">
    <div class="mx-auto grid w-full max-w-xl gap-6">
      <div>
        <p class="text-13 font-bold text-ink-mute">나의 계정</p>
        <h1 class="mt-2 text-30 font-black tracking-tighter text-ink">내 정보</h1>
      </div>
      <section v-if="completed" class="rounded-2xl border border-line bg-surface p-8" role="status">
        <h2 class="text-24 font-extrabold text-ink">탈퇴가 완료됐어요.</h2>
        <p class="mt-3 text-15 text-ink-body">그동안 함께해 주셔서 감사해요.</p>
        <RouterLink to="/community" class="mt-6 inline-block text-15 font-bold text-brand"
          >커뮤니티로 돌아가기 →</RouterLink
        >
      </section>
      <section v-else-if="!auth.isLoggedIn" class="rounded-2xl border border-line bg-surface p-8">
        <h2 class="text-20 font-extrabold text-ink">로그인이 필요해요.</h2>
        <p class="mt-3 text-15 text-ink-body">내 정보를 확인하려면 먼저 로그인해 주세요.</p>
        <RouterLink to="/login?returnTo=/me" class="mt-6 inline-block text-15 font-bold text-brand"
          >로그인하기 →</RouterLink
        >
      </section>
      <BaseSkeleton v-else-if="info.isPending.value" class="h-40" />
      <BaseErrorState
        v-else-if="info.isError.value"
        title="내 정보를 불러오지 못했어요."
        @retry="info.refetch()"
      />
      <template v-else-if="info.data.value">
        <section
          class="rounded-2xl border border-line bg-surface p-6 desktop:p-8"
          aria-label="회원 정보"
        >
          <h2 class="text-20 font-extrabold text-ink">{{ info.data.value.nickname }}</h2>
          <dl class="mt-6 grid gap-4 text-15">
            <div class="flex justify-between gap-4">
              <dt class="text-ink-mute">로그인 방식</dt>
              <dd class="font-bold text-ink">
                {{ info.data.value.loginType === 'EMAIL' ? '이메일' : '카카오' }}
              </dd>
            </div>
            <div v-if="info.data.value.email" class="grid gap-1">
              <dt class="text-ink-mute">이메일</dt>
              <dd class="break-all font-semibold text-ink">{{ info.data.value.email }}</dd>
            </div>
          </dl>
        </section>
        <WithdrawalPanel
          v-if="info.data.value.loginType === 'EMAIL'"
          @withdrawn="completed = true"
        />
        <p v-else class="text-14 text-ink-sub">카카오 계정 탈퇴는 준비 중이에요.</p>
        <BaseButton variant="text" @click="$router.push('/community')"
          >커뮤니티로 돌아가기</BaseButton
        >
      </template>
    </div>
  </AppLayout>
</template>
