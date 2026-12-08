<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { normalizePageParam, toApiPage } from '@/features/community'
import { FollowMemberList, useFollowList, type FollowListKind } from '@/features/member'
import { ApiError } from '@/shared/api'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseEmptyState from '@/shared/components/BaseEmptyState.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'

const props = defineProps<{ kind: FollowListKind }>()
const route = useRoute()
const router = useRouter()
const memberId = computed(() => Number(route.params.memberId))
const kind = computed(() => props.kind)
const screenPage = computed(() => normalizePageParam(route.query.page as string | undefined))
const apiPage = computed(() => toApiPage(screenPage.value))
const { member, list, validId } = useFollowList(memberId, kind, apiPage)
const { data: info, isError: memberFailed, refetch: retryMember } = member
const { data, isPending, isError, refetch } = list
const notFound = computed(
  () =>
    !validId.value ||
    [member.error.value, list.error.value].some(
      (error) => error instanceof ApiError && error.code === 'MEMBER_NOT_FOUND',
    ),
)
const totalPages = computed(() =>
  data.value ? Math.ceil(data.value.page.totalCount / data.value.page.size) : 0,
)
const tabs: { kind: FollowListKind; label: string }[] = [
  { kind: 'followers', label: '팔로워' },
  { kind: 'following', label: '팔로잉' },
]
function goToPage(page: number) {
  router.push({ query: { ...route.query, page: String(page) } })
}
</script>

<template>
  <AppLayout :nav="[{ to: '/community', label: '커뮤니티' }]" tone="page">
    <BaseEmptyState v-if="notFound" title="찾을 수 없는 회원이에요" />
    <!-- 기준 회원을 확인하지 못하면 누구의 목록인지 알 수 없어 목록을 보여주지 않는다 -->
    <BaseErrorState v-else-if="memberFailed" @retry="retryMember()" />
    <template v-else>
      <header class="mb-4">
        <RouterLink
          v-if="info"
          :to="`/members/${memberId}`"
          class="text-24 font-black text-ink hover:underline"
          >{{ info.nickname }}</RouterLink
        >
        <nav aria-label="팔로워·팔로잉 전환" class="mt-3 flex gap-2">
          <RouterLink
            v-for="tab in tabs"
            :key="tab.kind"
            :to="`/members/${memberId}/${tab.kind}`"
            :aria-current="tab.kind === kind ? 'page' : undefined"
            :class="[
              'rounded-md px-3 py-1.5 text-14 font-semibold',
              tab.kind === kind ? 'bg-ink text-white' : 'text-ink-label hover:bg-page',
            ]"
            >{{ tab.label }}</RouterLink
          >
        </nav>
      </header>
      <FollowMemberList
        :data="data"
        :is-pending="isPending"
        :is-error="isError"
        :kind="kind"
        @retry="refetch()"
      />
      <nav
        v-if="!isPending && !isError && totalPages > 0"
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
    </template>
  </AppLayout>
</template>
