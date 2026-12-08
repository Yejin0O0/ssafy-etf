<script setup lang="ts">
import BaseEmptyState from '@/shared/components/BaseEmptyState.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import PostListItem from './PostListItem.vue'
import type { PostListResponse } from '../api/communityApi'

withDefaults(
  defineProps<{
    data: PostListResponse | undefined
    isPending: boolean
    isError: boolean
    emptyTitle?: string
  }>(),
  { emptyTitle: '아직 글이 없어요' },
)

defineEmits<{ retry: [] }>()
</script>

<template>
  <div aria-busy="true" v-if="isPending" class="grid gap-3 py-4">
    <BaseSkeleton v-for="n in 5" :key="n" shape="text" :lines="2" />
  </div>

  <BaseErrorState v-else-if="isError" @retry="$emit('retry')" />

  <!-- totalCount === 0: 글이 아직 없음 -->
  <BaseEmptyState v-else-if="!data || Number(data.page.totalCount) === 0" :title="emptyTitle" />

  <!-- items가 비어있지만 totalCount > 0: 범위를 넘은 페이지 — 빈 목록만 표시 -->
  <ul v-else class="rounded-xl border border-line bg-surface" aria-label="게시글 목록">
    <PostListItem v-for="post in data.items" :key="post.id" :post="post" />
  </ul>
</template>
