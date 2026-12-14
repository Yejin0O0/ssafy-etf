<script setup lang="ts">
import { toRef } from 'vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import { formatPostDate, getCharacterImage, getCharacterTypeName } from '@/shared/format'
import { useCommentList } from '../api/useCommentList'

// 댓글 목록(MVP-C06). 오래된 순으로 한 번에 모두 보여주고 대댓글·페이지 번호는 없다.
const props = defineProps<{ postId: number }>()

const { data, isPending, isError, refetch } = useCommentList(toRef(props, 'postId'))
</script>

<template>
  <section aria-labelledby="comment-heading" class="border-t border-line-soft pt-6">
    <h2 id="comment-heading" class="flex gap-1 text-16 font-extrabold tracking-tight text-ink">
      <span>댓글</span>
      <span v-if="data" data-testid="comment-count">{{ data.items.length }}</span>
    </h2>

    <div v-if="isPending" class="grid gap-3 py-4">
      <BaseSkeleton shape="text" :lines="2" />
    </div>

    <ul v-else-if="data" class="mt-2 divide-y divide-line-soft">
      <li v-for="comment in data.items" :key="comment.id" data-testid="comment" class="py-4">
        <div class="flex items-center gap-2 text-12 text-ink-mute">
          <!-- 탈퇴한 회원: 빈 회색 원. 그 외: 유형 캐릭터(결과 없음이면 peek) -->
          <div
            v-if="comment.authorNickname == null"
            data-testid="withdrawn-avatar"
            class="size-5 flex-none rounded-full bg-sunken"
            aria-hidden="true"
          />
          <img
            v-else
            :src="getCharacterImage(comment.characterType)"
            :title="getCharacterTypeName(comment.characterType)"
            alt=""
            aria-hidden="true"
            class="size-5 flex-none rounded-full object-cover"
          />
          <span class="font-bold text-ink-body">{{ comment.authorNickname ?? '탈퇴한 회원' }}</span>
          <span aria-hidden="true">·</span>
          <time :datetime="comment.createdAt">{{ formatPostDate(comment.createdAt) }}</time>
          <span v-if="comment.updatedAt">(수정됨)</span>

          <!-- MVP-C08·C09 구현 전 자리 표시. 탈퇴한 회원의 댓글은 누구도 고칠 수 없다(MVP-A06) -->
          <div v-if="comment.isOwner && comment.authorNickname != null" class="ml-auto flex gap-2">
            <button
              type="button"
              data-testid="comment-edit-button"
              class="text-12 text-ink-mute hover:text-ink"
            >
              수정
            </button>
            <button
              type="button"
              data-testid="comment-delete-button"
              class="text-12 text-ink-mute hover:text-caution"
            >
              삭제
            </button>
          </div>
        </div>
        <p class="mt-2 whitespace-pre-line break-words text-14 text-ink">{{ comment.content }}</p>
      </li>
    </ul>
    <!-- 한 번 읽은 목록은 다시 읽다 실패해도 그대로 둔다 -->
    <BaseErrorState v-else-if="isError" class="mt-4" @retry="refetch()" />
  </section>
</template>
