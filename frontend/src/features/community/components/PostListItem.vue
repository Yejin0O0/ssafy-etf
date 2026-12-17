<script setup lang="ts">
import BaseBadge from '@/shared/components/BaseBadge.vue'
import { formatPostDate } from '@/shared/format'
import type { PostSummaryItem } from '../api/communityApi'
import PostAuthor from './PostAuthor.vue'

defineProps<{ post: PostSummaryItem }>()
</script>

<template>
  <!-- 행 어디를 눌러도 글 상세로 가도록 글 링크가 행 전체를 덮는다(after). 작성자 링크는 그 위에 따로 둔다.
       링크 안에 링크를 넣지 않는다 -->
  <li class="relative flex flex-col gap-1 border-b border-line-soft px-4 py-4 hover:bg-page">
    <div class="flex items-start gap-2">
      <RouterLink
        :to="`/community/${post.id}`"
        class="flex-1 text-15 font-semibold text-ink line-clamp-2 after:absolute after:inset-0 focus-visible:outline-2 focus-visible:outline-focus"
      >
        {{ post.title }}
      </RouterLink>
      <span class="flex-none font-mono text-13 text-ink-mute">[{{ post.commentCount }}]</span>
    </div>

    <div v-if="post.etfTicker" class="flex items-center gap-1">
      <BaseBadge v-if="post.etfIsDelisted" tone="caution">상장폐지</BaseBadge>
      <span class="font-mono text-12 text-brand">{{ post.etfTicker }}</span>
    </div>

    <div class="flex items-center gap-2 text-12 text-ink-mute">
      <PostAuthor
        class="relative"
        :member-id="post.authorMemberId"
        :nickname="post.authorNickname"
        :character-type="post.characterType"
      />
      <span aria-hidden="true">·</span>
      <time :datetime="post.createdAt">{{ formatPostDate(post.createdAt) }}</time>
    </div>
  </li>
</template>
