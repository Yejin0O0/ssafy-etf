<script setup lang="ts">
import { computed, nextTick, onScopeDispose, ref, toRef, useTemplateRef, watch } from 'vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import { formatPostDate, getCharacterImage, getCharacterTypeName } from '@/shared/format'
import { useCommentList } from '../api/useCommentList'
import { ApiError } from '@/shared/api'
import { useConfirmedComments } from '../api/useConfirmedComments'
import CommentEditForm from './CommentEditForm.vue'

// 댓글 목록(MVP-C06). 오래된 순으로 한 번에 모두 보여주고 대댓글·페이지 번호는 없다.
const props = defineProps<{ postId: number }>()
const emit = defineEmits<{ postNotFound: [] }>()

const { data, isPending, isError, error, refetch } = useCommentList(toRef(props, 'postId'))
watch(
  [isError, error],
  ([failed, cause]) => {
    if (failed && cause instanceof ApiError && cause.code === 'POST_NOT_FOUND') emit('postNotFound')
  },
  { immediate: true },
)
const { data: confirmed } = useConfirmedComments(toRef(props, 'postId'))
const displayed = computed(() => {
  const listed = data.value?.items ?? []
  return [
    ...listed,
    ...(confirmed.value ?? []).filter((item) => !listed.some((comment) => comment.id === item.id)),
  ]
})

// 댓글 수정(MVP-C08). 한 번에 한 댓글만 그 자리에서 고친다
const editingId = ref<number | null>(null)
// 수정 결과는 요청을 보낸 방문에서만 안내한다. 다른 글로 바뀌거나 화면을 떠나면 방문이 끝나고,
// 같은 글로 돌아와도(목록을 재사용해도) 새 방문이라 앞 요청은 안내하지 않는다
let visit = 0
onScopeDispose(() => visit++)
function trackVisit() {
  const started = visit
  return () => visit === started
}
// 다른 글로 바뀌면 앞 글의 입력창을 닫는다
watch(
  () => props.postId,
  () => {
    visit++
    editingId.value = null
  },
)
// 저장·취소로 닫으면 키보드 사용자가 자리를 잃지 않게 그 댓글의 수정 버튼으로 포커스를 돌린다
const section = useTemplateRef<HTMLElement>('section')
async function closeEdit(commentId: number) {
  editingId.value = null
  await nextTick()
  section.value
    ?.querySelector<HTMLElement>(
      `[data-comment-id="${commentId}"] [data-testid="comment-edit-button"]`,
    )
    ?.focus()
}
// 다시 읽은 목록에서 고치던 댓글이 사라지거나 내 댓글이 아니게 되면(로그인 변경 등) 닫는다
watch(displayed, (list) => {
  if (editingId.value === null) return
  const editing = list.find((comment) => comment.id === editingId.value)
  if (!editing?.isOwner || editing.authorNickname == null) editingId.value = null
})
</script>

<template>
  <section ref="section" aria-labelledby="comment-heading" class="border-t border-line-soft pt-6">
    <h2 id="comment-heading" class="flex gap-1 text-16 font-extrabold tracking-tight text-ink">
      <span>댓글</span>
      <span v-if="data" data-testid="comment-count">{{ displayed.length }}</span>
    </h2>

    <div v-if="isPending && displayed.length === 0" class="grid gap-3 py-4">
      <BaseSkeleton shape="text" :lines="2" />
    </div>

    <ul v-else-if="data || displayed.length" class="mt-2 divide-y divide-line-soft">
      <li
        v-for="comment in displayed"
        :key="comment.id"
        data-testid="comment"
        :data-comment-id="comment.id"
        class="py-4"
      >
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

          <!-- 삭제는 MVP-C09 구현 전 자리 표시. 탈퇴한 회원의 댓글은 누구도 고칠 수 없다(MVP-A06) -->
          <div v-if="comment.isOwner && comment.authorNickname != null" class="ml-auto flex gap-2">
            <!-- 고치는 중에는 다른 댓글로 옮겨 쓰던 내용과 저장 결과를 잃지 않게 수정 버튼을 숨긴다 -->
            <button
              v-if="editingId === null"
              type="button"
              data-testid="comment-edit-button"
              class="text-12 text-ink-mute hover:text-ink"
              @click="editingId = comment.id"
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
        <CommentEditForm
          v-if="editingId === comment.id"
          :post-id="postId"
          :track-visit="trackVisit"
          :comment="comment"
          @close="closeEdit(comment.id)"
        />
        <p v-else class="mt-2 whitespace-pre-line break-words text-14 text-ink">
          {{ comment.content }}
        </p>
      </li>
    </ul>
    <!-- 한 번 읽은 목록은 다시 읽다 실패해도 그대로 둔다 -->
    <BaseErrorState v-if="!data && isError" class="mt-4" @retry="refetch()" />
  </section>
</template>
