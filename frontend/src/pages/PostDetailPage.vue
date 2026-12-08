<script setup lang="ts">
import { useRoute } from 'vue-router'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseBadge from '@/shared/components/BaseBadge.vue'
import { formatPostDate, getCharacterImage, getCharacterTypeName } from '@/shared/format'
import { usePostDetail } from '@/features/community'

const route = useRoute()
const postId = Number(route.params.postId)

const NAV = [{ to: '/community', label: '커뮤니티' }]

const { data: post, isPending, isError } = usePostDetail(postId)
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <div v-if="isPending" class="py-12 text-center text-14 text-ink-mute">불러오는 중...</div>

    <div v-else-if="isError || !post" class="py-12 text-center">
      <p class="text-15 font-semibold text-ink">찾을 수 없는 글이에요</p>
      <RouterLink to="/community" class="mt-4 inline-block text-14 text-brand"
        >목록으로 이동</RouterLink
      >
    </div>

    <article v-else>
      <header class="border-b border-line-soft pb-4">
        <h1 class="text-20 font-black tracking-tighter text-ink desktop:text-24">
          {{ post.title }}
        </h1>

        <div class="mt-2 flex items-center gap-2 text-12 text-ink-mute">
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
          <span v-if="post.updatedAt" class="text-ink-mute">(수정됨)</span>
        </div>

        <div v-if="post.etfTicker" class="mt-2 flex items-center gap-1">
          <BaseBadge v-if="post.etfIsDelisted" tone="caution">상장폐지</BaseBadge>
          <RouterLink :to="`/etfs/${post.etfTicker}`" class="font-mono text-12 text-brand">{{
            post.etfTicker
          }}</RouterLink>
        </div>
      </header>

      <section class="py-6">
        <p class="whitespace-pre-line text-15 text-ink">{{ post.content }}</p>
      </section>

      <div v-if="post.isOwner" class="flex gap-2 border-t border-line-soft pt-4">
        <button class="text-14 text-ink-mute hover:text-ink">수정</button>
        <button class="text-14 text-ink-mute hover:text-caution">삭제</button>
      </div>

      <footer class="mt-8 rounded-xl bg-page px-4 py-3 text-13 text-ink-mute">
        작성자 개인 의견이에요. 최종 판단은 직접 해주세요.
      </footer>
    </article>
  </AppLayout>
</template>
