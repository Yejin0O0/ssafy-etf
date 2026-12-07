<script setup lang="ts">
import BaseBadge from '@/shared/components/BaseBadge.vue'
import type { PostSummaryItem } from '../api/communityApi'

defineProps<{ post: PostSummaryItem }>()

function formatDate(iso: string) {
  const d = new Date(iso)
  return `${d.getFullYear()}.${String(d.getMonth() + 1).padStart(2, '0')}.${String(d.getDate()).padStart(2, '0')}`
}
</script>

<template>
  <li class="border-b border-line-soft hover:bg-page">
    <RouterLink
      :to="`/community/${post.id}`"
      class="flex flex-col gap-1 px-4 py-4 focus-visible:outline-2 focus-visible:outline-focus"
    >
      <div class="flex items-start gap-2">
        <span class="flex-1 text-15 font-semibold text-ink line-clamp-2">{{ post.title }}</span>
        <span v-if="post.commentCount > 0" class="flex-none text-13 text-ink-mute font-mono">
          [{{ post.commentCount }}]
        </span>
      </div>

      <div v-if="post.etfTicker" class="flex items-center gap-1">
        <BaseBadge v-if="post.etfIsDelisted" tone="caution">상장폐지</BaseBadge>
        <span class="text-12 font-mono text-brand">{{ post.etfTicker }}</span>
      </div>

      <div class="flex items-center gap-2 text-12 text-ink-mute">
        <span>{{ post.authorNickname ?? '탈퇴한 회원' }}</span>
        <span aria-hidden="true">·</span>
        <time :datetime="post.createdAt">{{ formatDate(post.createdAt) }}</time>
      </div>
    </RouterLink>
  </li>
</template>
