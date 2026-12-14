<script setup lang="ts">
import { computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, getErrorMessage } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseBadge from '@/shared/components/BaseBadge.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import { formatPostDate, getCharacterImage, getCharacterTypeName } from '@/shared/format'
import { CommentForm, CommentList, usePostDetail } from '@/features/community'

const router = useRouter()
const route = useRoute()
const toast = useToast()
const postId = computed(() => Number(route.params.postId))

if (isNaN(postId.value)) {
  toast.show(getErrorMessage(new ApiError(404, 'POST_NOT_FOUND', [])))
  router.replace('/community')
}

const NAV = [{ to: '/community', label: '커뮤니티' }]

const { data: post, isPending, isError, error, refetch } = usePostDetail(postId)

const isPostNotFound = computed(
  () => isError.value && error.value instanceof ApiError && error.value.code === 'POST_NOT_FOUND',
)

watch(
  isPostNotFound,
  (val) => {
    if (!val) return
    toast.show(getErrorMessage(error.value))
    router.replace('/community')
  },
  { immediate: true },
)
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <div v-if="isPending" class="grid gap-3 py-4">
      <BaseSkeleton shape="text" :lines="3" />
    </div>

    <article v-else-if="post">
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
          <RouterLink :to="`/etf/${post.etfTicker}`" class="font-mono text-12 text-brand">{{
            post.etfTicker
          }}</RouterLink>
        </div>
      </header>

      <section class="py-6">
        <p class="whitespace-pre-line text-15 text-ink">{{ post.content }}</p>
      </section>

      <div v-if="post.isOwner" class="flex gap-2 border-t border-line-soft pt-4">
        <!-- MVP-C04·C05 구현 전 자리 표시 -->
        <button
          type="button"
          data-testid="edit-button"
          class="text-14 text-ink-mute hover:text-ink"
        >
          수정
        </button>
        <button
          type="button"
          data-testid="delete-button"
          class="text-14 text-ink-mute hover:text-caution"
        >
          삭제
        </button>
      </div>

      <footer class="mt-8 rounded-xl bg-page px-4 py-3 text-13 text-ink-mute">
        작성자 개인 의견이에요. 최종 판단은 직접 해주세요.
      </footer>

      <CommentList :post-id="post.id" class="mt-8" />
      <CommentForm :key="post.id" :post-id="post.id" />
    </article>

    <!-- 글을 한 번 읽은 뒤에는 다시 읽다 실패해도 글과 쓰던 댓글을 그대로 둔다 -->
    <BaseErrorState v-else-if="isError && !isPostNotFound" @retry="refetch()" />
  </AppLayout>
</template>
