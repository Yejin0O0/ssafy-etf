<script setup lang="ts">
import BaseBadge from '@/shared/components/BaseBadge.vue'
import { formatPostDate, getCharacterImage, getCharacterTypeName } from '@/shared/format'
import type { PostSummaryItem } from '../api/communityApi'

defineProps<{ post: PostSummaryItem }>()
</script>

<template>
  <li class="border-b border-line-soft hover:bg-page">
    <RouterLink
      :to="`/community/${post.id}`"
      class="flex flex-col gap-1 px-4 py-4 focus-visible:outline-2 focus-visible:outline-focus"
    >
      <div class="flex items-start gap-2">
        <span class="flex-1 text-15 font-semibold text-ink line-clamp-2">{{ post.title }}</span>
        <span class="flex-none font-mono text-13 text-ink-mute">[{{ post.commentCount }}]</span>
      </div>

      <div v-if="post.etfTicker" class="flex items-center gap-1">
        <BaseBadge v-if="post.etfIsDelisted" tone="caution">상장폐지</BaseBadge>
        <span class="font-mono text-12 text-brand">{{ post.etfTicker }}</span>
      </div>

      <div class="flex items-center gap-2 text-12 text-ink-mute">
        <!-- 탈퇴한 회원: 빈 회색 원. 그 외: 유형 캐릭터(결과 없음이면 peek) -->
        <div
          v-if="post.authorNickname === null"
          class="size-5 flex-none rounded-full bg-sunken"
          aria-hidden="true"
        />
        <img
          v-else
          :src="getCharacterImage(post.characterType)"
          :title="getCharacterTypeName(post.characterType)"
          alt=""
          aria-hidden="true"
          class="size-5 flex-none rounded-full object-cover"
        />
        <span>{{ post.authorNickname ?? '탈퇴한 회원' }}</span>
        <span aria-hidden="true">·</span>
        <time :datetime="post.createdAt">{{ formatPostDate(post.createdAt) }}</time>
      </div>
    </RouterLink>
  </li>
</template>
