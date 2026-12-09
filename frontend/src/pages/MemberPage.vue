<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/features/auth'
import { PostList, normalizePageParam, toApiPage } from '@/features/community'
import { MemberPageHeader, useMemberPage } from '@/features/member'
import { ApiError } from '@/shared/api'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseEmptyState from '@/shared/components/BaseEmptyState.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import LoginPromptDialog from '@/shared/components/LoginPromptDialog.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const memberId = computed(() => Number(route.params.memberId))
const screenPage = computed(() => normalizePageParam(route.query.page as string | undefined))
const apiPage = computed(() => toApiPage(screenPage.value))
const { member, posts, follow, toggleFollow, validId } = useMemberPage(memberId, apiPage)
const { data: info, isPending, isError, error, refetch } = member
const { data: postData, isPending: postsPending, isError: postsError, refetch: retryPosts } = posts
const { isPending: followPending, isError: followFailed } = follow
const notFound = computed(
  () =>
    !validId.value ||
    (error.value instanceof ApiError && error.value.code === 'MEMBER_NOT_FOUND') ||
    (posts.error.value instanceof ApiError && posts.error.value.code === 'MEMBER_NOT_FOUND'),
)
const totalPages = computed(() =>
  postData.value ? Math.ceil(postData.value.page.totalCount / postData.value.page.size) : 0,
)
const loginOpen = ref(false)
function followClick() {
  if (!auth.isLoggedIn) loginOpen.value = true
  else toggleFollow()
}
function login() {
  // 로그인 화면이 returnTo를 받아 돌아온다(MVP-A03). 로그인 후 팔로우는 자동 실행하지 않는다.
  router.push({ path: '/login', query: { returnTo: route.fullPath } })
}
function goToPage(page: number) {
  router.push({ query: { ...route.query, page: String(page) } })
}
</script>

<template>
  <AppLayout :nav="[{ to: '/community', label: '커뮤니티' }]" tone="page">
    <BaseEmptyState v-if="notFound" title="찾을 수 없는 회원이에요" />
    <div v-else-if="isPending" aria-busy="true"><BaseSkeleton shape="text" :lines="3" /></div>
    <BaseErrorState v-else-if="isError" @retry="refetch()" />
    <template v-else-if="info">
      <MemberPageHeader
        :member="info"
        :is-logged-in="auth.isLoggedIn"
        :pending="followPending"
        :failed="followFailed"
        @follow="followClick"
      />
      <section class="mt-6" aria-label="작성한 게시글">
        <h2 class="mb-4 text-18 font-bold text-ink">작성한 글</h2>
        <PostList
          :data="postData"
          :is-pending="postsPending"
          :is-error="postsError"
          empty-title="아직 쓴 글이 없어요"
          @retry="retryPosts()"
        />
        <nav
          v-if="!postsPending && !postsError && totalPages > 0"
          aria-label="페이지 번호"
          class="mt-6 flex flex-wrap justify-center gap-1"
        >
          <button
            v-for="p in totalPages"
            :key="p"
            :aria-current="p === screenPage ? 'page' : undefined"
            :class="[
              'h-9 w-9 rounded-md text-14 font-semibold',
              p === screenPage ? 'bg-ink text-white' : 'text-ink-label hover:bg-page',
            ]"
            @click="goToPage(p)"
          >
            {{ p }}
          </button>
        </nav>
      </section>
    </template>
    <LoginPromptDialog
      v-model:is-open="loginOpen"
      reason="로그인하면 회원을 팔로우할 수 있어요."
      @login="login"
    />
  </AppLayout>
</template>
