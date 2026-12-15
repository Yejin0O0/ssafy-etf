<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  authPagePath,
  NicknameEditor,
  useAuthStore,
  useLogout,
  useMyInfo,
  WithdrawalPanel,
} from '@/features/auth'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import { useToast } from '@/shared/composables/useToast'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const toast = useToast()
const info = useMyInfo()
const logout = useLogout()
// 비회원은 라우터가 로그인 화면으로 보낸다. 화면에 있는 동안 다른 탭에서 로그아웃하면 이 안내를 보여준다.
// 이 화면에서 로그아웃하면 메인 화면으로 가는 동안 안내를 띄우지 않는다
const loginPath = computed(() => authPagePath('/login', route.fullPath))
// 탈퇴하면 메인 화면으로 간다(MVP-A06). 이동하는 동안 로그인 안내 대신 완료를 보여준다.
// 내 정보 화면을 기록에서 바꿔 뒤로 가기로 돌아오지 않게 한다
const completed = ref(false)
function onWithdrawn() {
  completed.value = true
  toast.show('탈퇴가 완료됐어요. 그동안 함께해 주셔서 감사해요.')
  void router.replace('/')
}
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
      <section
        v-else-if="!auth.isLoggedIn && !logout.isPending.value"
        class="rounded-2xl border border-line bg-surface p-8"
      >
        <h2 class="text-20 font-extrabold text-ink">로그인이 필요해요.</h2>
        <p class="mt-3 text-15 text-ink-body">내 정보를 확인하려면 먼저 로그인해 주세요.</p>
        <RouterLink :to="loginPath" class="mt-6 inline-block text-15 font-bold text-brand"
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
          <NicknameEditor :nickname="info.data.value.nickname" />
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
          <div class="mt-6 flex flex-wrap items-center gap-x-4 gap-y-2 text-15 text-ink-label">
            <RouterLink
              :to="`/members/${info.data.value.memberId}/followers`"
              class="hover:text-ink hover:underline"
              >팔로워 {{ info.data.value.followerCount }}</RouterLink
            >
            <RouterLink
              :to="`/members/${info.data.value.memberId}/following`"
              class="hover:text-ink hover:underline"
              >팔로잉 {{ info.data.value.followingCount }}</RouterLink
            >
            <RouterLink
              :to="`/members/${info.data.value.memberId}`"
              class="font-bold text-brand desktop:ml-auto"
              >내 회원 페이지 보기 →</RouterLink
            >
          </div>
        </section>
        <WithdrawalPanel :login-type="info.data.value.loginType" @withdrawn="onWithdrawn" />
        <BaseButton variant="text" @click="$router.push('/community')"
          >커뮤니티로 돌아가기</BaseButton
        >
      </template>
      <!-- 내 정보 조회가 실패해도 로그아웃할 수 있게 조회 결과와 상관없이 둔다 -->
      <BaseButton
        v-if="auth.isLoggedIn && !completed"
        variant="secondary"
        :disabled="logout.isPending.value"
        @click="logout.mutate()"
        >로그아웃</BaseButton
      >
    </div>
  </AppLayout>
</template>
