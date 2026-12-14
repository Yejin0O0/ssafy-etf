<script setup lang="ts">
import { computed, ref, toRef, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ApiError, getErrorMessage, isRequestCanceled } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseDialog from '@/shared/components/BaseDialog.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import { formatPostDate, getCharacterImage, getCharacterTypeName } from '@/shared/format'
import { useCommentList } from '../api/useCommentList'
import { useDeleteComment } from '../api/useDeleteComment'

// 댓글 목록(MVP-C06). 오래된 순으로 한 번에 모두 보여주고 대댓글·페이지 번호는 없다.
const props = defineProps<{ postId: number }>()

const router = useRouter()
const toast = useToast()
const { data, isPending, isError, refetch } = useCommentList(toRef(props, 'postId'))

// 댓글 삭제(MVP-C09). 확인창에서 확인해야 지운다. 지운 댓글은 useDeleteComment가 목록에서 빼 댓글 수도 준다
const deletion = useDeleteComment()
// 지금 글의 삭제가 진행 중인지. 다른 글로 바뀐 뒤에는 앞 글의 요청이 남아 있어도 새 확인창을 막지 않는다
const isDeleting = computed(
  () => deletion.isPending.value && deletion.variables.value?.postId === props.postId,
)
// 확인창을 연 글·댓글. 확인할 때 이 댓글만 지운다
const deleteTarget = ref<{ postId: number; commentId: number } | null>(null)

// 같은 상세 화면이 다른 글로 바뀌면 앞 글의 확인창을 닫는다
watch(
  () => props.postId,
  () => {
    deleteTarget.value = null
  },
)

function openDeleteDialog(commentId: number) {
  deleteTarget.value = { postId: props.postId, commentId }
}

// 요청 중에는 창을 닫지 않는다. 닫아도 삭제는 멈추지 않아 취소한 것처럼 보이면 안 된다
function setDeleteDialogOpen(open: boolean) {
  if (!open && isDeleting.value) return
  if (!open) deleteTarget.value = null
}

function confirmDelete() {
  const target = deleteTarget.value
  if (target === null || target.postId !== props.postId) return
  deletion.mutate(target, {
    onSuccess: () => {
      if (deleteTarget.value === target) deleteTarget.value = null
    },
    onError: (e) => {
      if (deleteTarget.value === target) deleteTarget.value = null
      // 요청 중 로그인이 바뀌었다. 새 로그인 화면에 앞 계정의 결과를 안내하지 않는다
      if (isRequestCanceled(e)) return
      // 다른 글로 바뀐 화면에는 앞 글의 결과를 안내하지 않는다
      if (target.postId !== props.postId) return
      toast.show(getErrorMessage(e))
      // 글이 없거나 삭제됐다(MVP-C05~C09 공통). 댓글이 없으면(COMMENT_NOT_FOUND) 목록만 다시 불러 글에 남는다
      if (e instanceof ApiError && e.code === 'POST_NOT_FOUND') router.replace('/community')
    },
  })
}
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

    <BaseErrorState v-else-if="isError" class="mt-4" @retry="refetch()" />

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

          <!-- 수정은 MVP-C08 구현 전 자리 표시. 탈퇴한 회원의 댓글은 누구도 고치거나 지울 수 없다(MVP-A06) -->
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
              @click="openDeleteDialog(comment.id)"
            >
              삭제
            </button>
          </div>
        </div>
        <p class="mt-2 whitespace-pre-line break-words text-14 text-ink">{{ comment.content }}</p>
      </li>
    </ul>

    <BaseDialog
      :is-open="deleteTarget !== null"
      title="댓글을 삭제할까요?"
      description="삭제하면 되돌릴 수 없어요."
      @update:is-open="setDeleteDialogOpen"
    >
      <template #actions>
        <BaseButton
          variant="secondary"
          size="sm"
          :disabled="isDeleting"
          @click="setDeleteDialogOpen(false)"
        >
          취소
        </BaseButton>
        <BaseButton size="sm" :disabled="isDeleting" @click="confirmDelete"> 삭제 </BaseButton>
      </template>
    </BaseDialog>
  </section>
</template>
