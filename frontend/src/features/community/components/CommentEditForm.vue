<script setup lang="ts">
import { computed, onMounted, onScopeDispose, ref, useId, useTemplateRef, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ApiError, getErrorMessage, isRequestCanceled } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import BaseButton from '@/shared/components/BaseButton.vue'
import { normalizeUserText, userTextLength } from '@/shared/format'
import type { CommentItem } from '../api/communityApi'
import { useUpdateComment } from '../api/useUpdateComment'
import { COMMENT_MAX_LENGTH, commentInputError } from '../commentInput'

/**
 * 댓글 수정 (MVP-C08). 댓글 목록의 그 자리에서 기존 본문으로 한 번 채워 고친다.
 * 입력 규칙은 작성(MVP-C07)과 같다. 실패하면 입력을 지우지 않는다.
 */
const props = defineProps<{
  postId: number
  comment: CommentItem
  /** 요청 때 부르면, 그 방문(글·화면)이 계속되는지 알려 주는 함수를 돌려준다. 폼이 먼저 사라져도 목록이 답한다 */
  trackVisit: () => () => boolean
}>()
/** 저장했거나 취소했거나, 더 고칠 수 없게 돼 입력창을 닫는다 */
const emit = defineEmits<{ close: [] }>()

const FAILED = '댓글 수정에 실패했어요. 다시 시도해 주세요.'
const FORBIDDEN = '이 댓글은 수정할 수 없어요.'

const router = useRouter()
const toast = useToast()
const update = useUpdateComment()
const inputId = useId()
const input = useTemplateRef<HTMLTextAreaElement>('input')
let active = true
onScopeDispose(() => (active = false))

// 연 뒤에 목록을 다시 읽어도 쓰던 입력은 덮지 않는다
const content = ref(props.comment.content)
/** 한 번 저장을 눌러 본 뒤에만 입력 안내를 보여준다 */
const touched = ref(false)
const submitError = ref<string>()
const inputError = computed(() => (touched.value ? commentInputError(content.value) : null))
const count = computed(() => userTextLength(normalizeUserText(content.value)))

watch(content, () => {
  if (!commentInputError(content.value)) touched.value = false
})

onMounted(() => input.value?.focus())

function cancel() {
  if (update.isPending.value) return
  emit('close')
}

async function submit() {
  if (update.isPending.value) return
  touched.value = true
  if (commentInputError(content.value)) return
  submitError.value = undefined
  // 실패 안내는 요청을 보낸 방문에 그대로 있을 때만 한다. 없는 댓글을 목록에서 빼면 이 폼이 먼저 사라질 수 있어
  // 폼이 남아 있는지(active)가 아니라, 같은 주소로 다시 들어온 새 방문과도 구별되는 목록의 방문으로 판단한다
  const { postId } = props
  const isSameVisit = props.trackVisit()
  try {
    await update.mutateAsync({
      postId,
      commentId: props.comment.id,
      body: { content: normalizeUserText(content.value) },
    })
    if (active) emit('close')
  } catch (error) {
    // 화면을 떠났거나(돌아왔어도 새 방문이다) 다른 글로 바뀌었다
    if (!isSameVisit()) return
    // 요청 중 로그인이 바뀌었다. 다시 읽은 목록이 수정 버튼을 정한다
    if (isRequestCanceled(error)) return
    const code = error instanceof ApiError ? error.code : undefined
    if (code === 'POST_NOT_FOUND') {
      // 글이 없거나 삭제됐다(MVP-C05~C09 공통). 쓰던 내용은 이어가지 않는다
      toast.show(getErrorMessage(error))
      router.replace('/community')
    } else if (code === 'COMMENT_NOT_FOUND') {
      // 다른 곳에서 지운 댓글이다. 글에 남고 목록은 다시 읽는다
      toast.show(getErrorMessage(error))
      emit('close')
    } else if (code === 'FORBIDDEN') {
      // 내 댓글이 아니게 됐다(다른 계정, 탈퇴). 다시 눌러도 안 되니 알리고 닫는다. 다시 읽은 목록에서 수정 버튼이 사라진다
      toast.show(FORBIDDEN)
      emit('close')
    } else if (active) {
      submitError.value = FAILED
    }
  }
}
</script>

<template>
  <form
    data-testid="comment-edit-form"
    class="mt-2 grid gap-1.5"
    novalidate
    @submit.prevent="submit"
  >
    <label :for="inputId" class="sr-only">댓글 수정</label>
    <textarea
      :id="inputId"
      ref="input"
      v-model="content"
      name="comment-edit"
      rows="3"
      :readonly="update.isPending.value"
      :aria-invalid="inputError ? true : undefined"
      :aria-describedby="inputError ? `${inputId}-error` : undefined"
      :class="[
        'resize-y rounded-lg border-2 px-4 py-3 text-14 leading-relaxed text-ink outline-none transition duration-200 ease-soft',
        inputError
          ? 'border-caution bg-caution-soft'
          : 'border-transparent bg-sunken focus:border-focus focus:bg-surface',
      ]"
    />
    <div class="flex items-start justify-between gap-3">
      <p
        v-if="inputError"
        :id="`${inputId}-error`"
        data-error
        class="text-13 font-semibold text-caution"
      >
        {{ inputError }}
      </p>
      <p
        data-count="comment-edit"
        :class="[
          'ml-auto text-12',
          count > COMMENT_MAX_LENGTH ? 'font-bold text-caution' : 'text-ink-mute',
        ]"
      >
        {{ count }}/{{ COMMENT_MAX_LENGTH }}
      </p>
    </div>
    <p v-if="submitError" role="alert" class="text-14 font-semibold text-caution">
      {{ submitError }}
    </p>
    <div class="flex justify-end gap-2">
      <BaseButton
        type="button"
        data-testid="comment-edit-cancel"
        variant="text"
        size="sm"
        :disabled="update.isPending.value"
        @click="cancel"
      >
        취소
      </BaseButton>
      <BaseButton
        type="submit"
        data-testid="comment-edit-submit"
        variant="secondary"
        size="sm"
        :disabled="update.isPending.value"
      >
        저장
      </BaseButton>
    </div>
  </form>
</template>
