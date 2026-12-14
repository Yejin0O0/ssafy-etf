<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/features/auth'
import {
  PostList,
  normalizePageParam,
  toApiPage,
  useFollowingPostList,
  usePostList,
} from '@/features/community'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseTabs from '@/shared/components/BaseTabs.vue'
import LoginPromptDialog from '@/shared/components/LoginPromptDialog.vue'

type Tab = 'all' | 'following'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const NAV = [{ to: '/community', label: '커뮤니티' }]

const screenPage = computed(() => normalizePageParam(route.query.page as string | undefined))
const apiPage = computed(() => toApiPage(screenPage.value))

const tab = computed<Tab>(() => (route.query.tab === 'following' ? 'following' : 'all'))
const showFollowing = computed(() => tab.value === 'following' && auth.isLoggedIn)

// '팔로잉' 탭은 회원에게만 보인다 (MVP-C20)
const tabItems = computed(() =>
  auth.isLoggedIn
    ? [
        { value: 'all' as const, label: '전체' },
        { value: 'following' as const, label: '팔로잉' },
      ]
    : [{ value: 'all' as const, label: '전체' }],
)

// 탭을 바꾸면 1페이지로 간다
const selectedTab = computed<Tab>({
  get: () => tab.value,
  set: (next) => {
    router.push({ query: next === 'following' ? { tab: 'following' } : {} })
  },
})

const all = usePostList(
  apiPage,
  computed(() => tab.value === 'all'),
)
const following = useFollowingPostList(apiPage, showFollowing)
const current = computed(() => (showFollowing.value ? following : all))

const data = computed(() => current.value.data.value)
const isPending = computed(() => current.value.isPending.value)
const isError = computed(() => current.value.isError.value)

const emptyTitle = computed(() =>
  showFollowing.value && following.data.value?.followingCount === 0
    ? '팔로우한 회원이 없어요'
    : '아직 글이 없어요',
)

// 팔로잉 탭은 회원 화면이다. 비회원은 이 주소를 돌아갈 곳으로 두고 로그인 화면으로 보낸다.
// 히스토리의 이 자리는 '전체' 탭으로 바꿔 로그인 화면에서 뒤로 가면 '전체' 탭을 보여준다 (화면 주소 표)
watch(
  () => tab.value === 'following' && !auth.isLoggedIn,
  async (needsLogin) => {
    if (!needsLogin) return
    const returnTo = route.fullPath
    await router.replace({ path: '/community' })
    await router.push({ path: '/login', query: { returnTo } })
  },
  { immediate: true },
)

const totalPages = computed(() => {
  if (!data.value) return 1
  const { totalCount, size } = data.value.page
  return Math.max(1, Math.ceil(Number(totalCount) / size))
})

const hasPosts = computed(() => !!data.value && Number(data.value.page.totalCount) > 0)

// 비회원은 글쓰기 화면에 들르지 않고 로그인을 안내한다. 로그인하면 보던 목록으로 돌아온다 (MVP-C03, 화면 주소 표)
const loginOpen = ref(false)
let left = false
onBeforeUnmount(() => (left = true))
// 새로고침 직후 로그인 복원이 끝나기 전에 누를 수 있어 복원을 기다린 뒤 판단한다 (MVP-A02)
async function write() {
  await auth.whenRestored()
  // 기다리는 동안 다른 화면으로 떠났으면 그 화면을 바꾸지 않는다
  if (left) return
  if (auth.isLoggedIn) router.push('/community/new')
  else loginOpen.value = true
}
function login() {
  router.push({ path: '/login', query: { returnTo: route.fullPath } })
}

function goToPage(page: number) {
  const tabQuery = tab.value === 'following' ? { tab: 'following' } : {}
  router.push({ query: { ...tabQuery, page: String(page) } })
}
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <div class="flex items-center justify-between">
      <h1 class="text-24 font-black tracking-tighter text-ink desktop:text-30">커뮤니티</h1>
      <BaseButton size="sm" @click="write">글쓰기</BaseButton>
    </div>

    <BaseTabs
      v-model="selectedTab"
      :items="tabItems"
      label="게시글 탭"
      id-prefix="community"
      class="mt-6"
    />

    <div
      :id="`community-panel-${tab}`"
      role="tabpanel"
      :aria-labelledby="`community-tab-${tab}`"
      class="mt-4"
    >
      <PostList
        :data="data"
        :is-pending="isPending"
        :is-error="isError"
        :empty-title="emptyTitle"
        @retry="current.refetch()"
      />
    </div>

    <!-- totalCount > 0이면 범위를 넘은 페이지에서도 번호 줄을 표시한다 (MVP-C01) -->
    <nav
      v-if="!isPending && !isError && hasPosts"
      aria-label="페이지 번호"
      class="mt-6 flex justify-center gap-1"
    >
      <button
        v-for="p in totalPages"
        :key="p"
        :aria-current="p === screenPage ? 'page' : undefined"
        :class="[
          'flex h-9 w-9 items-center justify-center rounded-md font-mono text-14 font-semibold',
          p === screenPage ? 'bg-ink text-white' : 'text-ink-label hover:bg-page',
        ]"
        @click="goToPage(p)"
      >
        {{ p }}
      </button>
    </nav>
    <LoginPromptDialog
      v-model:is-open="loginOpen"
      reason="로그인하면 글을 쓸 수 있어요."
      @login="login"
    />
  </AppLayout>
</template>
