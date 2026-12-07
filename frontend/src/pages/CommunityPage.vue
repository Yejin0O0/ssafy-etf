<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AppLayout from '@/shared/components/AppLayout.vue'
import { PostList, normalizePageParam, toApiPage, usePostList } from '@/features/community'

const route = useRoute()
const router = useRouter()

const NAV = [{ to: '/community', label: '커뮤니티' }]

const screenPage = computed(() => normalizePageParam(route.query.page as string | undefined))
const apiPage = computed(() => toApiPage(screenPage.value))

const { data, isPending, isError, refetch } = usePostList(apiPage)

const totalPages = computed(() => {
  if (!data.value) return 1
  const { totalCount, size } = data.value.page
  return Math.max(1, Math.ceil(Number(totalCount) / size))
})

const hasPosts = computed(() => !!data.value && Number(data.value.page.totalCount) > 0)

function goToPage(page: number) {
  router.push({ query: { page: String(page) } })
}
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <div class="flex items-center justify-between">
      <h1 class="text-24 font-black tracking-tighter text-ink desktop:text-30">커뮤니티</h1>
      <!-- 비회원 로그인 유도는 auth(MVP-A) 완료 후 추가 -->
      <RouterLink
        to="/community/new"
        class="inline-flex h-9 items-center rounded-md border border-line bg-surface px-4 text-14 font-semibold text-ink hover:border-brand-line focus-visible:outline-2 focus-visible:outline-focus"
      >
        글쓰기
      </RouterLink>
    </div>

    <div class="mt-6">
      <PostList :data="data" :is-pending="isPending" :is-error="isError" @retry="refetch()" />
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
  </AppLayout>
</template>
