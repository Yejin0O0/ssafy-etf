<script setup lang="ts">
import { computed, ref, useId, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/features/auth'
import { ApiError, getErrorMessage, isRequestCanceled } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import BaseButton from '@/shared/components/BaseButton.vue'
import { normalizeUserText, userTextLength } from '@/shared/format'
import { useCreateComment } from '../api/useCreateComment'
import { COMMENT_MAX_LENGTH, commentInputError } from '../commentInput'

/**
 * 댓글 쓰기 (MVP-C07). 회원에게는 입력창, 비회원에게는 '로그인하고 댓글 남기기'를 보여준다.
 * 본문은 공통 규칙으로 정리한 값으로 검사하고 보낸다. 실패하면 입력을 지우지 않는다.
 */
const props = defineProps<{ postId: number }>()

const FAILED = '댓글 등록에 실패했어요. 다시 시도해 주세요.'

const auth = useAuthStore()
const route = useRoute()
const router = useRouter()
const toast = useToast()
const create = useCreateComment()
const inputId = useId()

const content = ref('')
/** 한 번 등록을 눌러 본 뒤에만 입력 안내를 보여준다 */
const touched = ref(false)
const submitError = ref<string>()
const inputError = computed(() => (touched.value ? commentInputError(content.value) : null))
const count = computed(() => userTextLength(normalizeUserText(content.value)))

// 입력이 고쳐지면 다음 등록 때 다시 판단한다
watch(content, () => {
  if (!commentInputError(content.value)) touched.value = false
})

function login() {
  // 로그인 뒤 같은 글로 돌아온다(MVP-A03). 쓰던 댓글은 이어가지 않는다
  router.push({ path: '/login', query: { returnTo: route.fullPath } })
}

function submit() {
  if (create.isPending.value) return
  touched.value = true
  if (commentInputError(content.value)) return
  submitError.value = undefined
  create.mutate(
    { postId: props.postId, body: { content: normalizeUserText(content.value) } },
    {
      onSuccess: () => {
        // 등록 중에는 입력을 막아 두므로 보낸 내용만 지운다
        content.value = ''
        touched.value = false
      },
      // 글이 삭제됐으면 상세와 같이 안내하고 목록으로 간다. 그 밖의 실패는 입력을 두고 다시 누르게 한다
      onError: (error) => {
        if (isRequestCanceled(error)) return // 다른 탭에서 로그아웃·계정 변경으로 취소됐다
        if (error instanceof ApiError && error.code === 'POST_NOT_FOUND') {
          toast.show(getErrorMessage(error))
          router.replace('/community')
        } else if (error instanceof ApiError && error.code === 'MEMBER_NOT_FOUND') {
          // 그사이 탈퇴한 계정이라 다시 눌러도 안 된다
          submitError.value = getErrorMessage(error)
        } else {
          submitError.value = FAILED
        }
      },
    },
  )
}
</script>

<template>
  <div class="mt-4">
    <BaseButton
      v-if="!auth.isLoggedIn"
      data-testid="comment-login"
      variant="secondary"
      class="w-full"
      @click="login"
    >
      로그인하고 댓글 남기기
    </BaseButton>
    <form
      v-else
      data-testid="comment-form"
      class="grid gap-1.5"
      novalidate
      @submit.prevent="submit"
    >
      <label :for="inputId" class="sr-only">댓글</label>
      <textarea
        :id="inputId"
        v-model="content"
        name="comment"
        rows="3"
        :readonly="create.isPending.value"
        placeholder="댓글을 남겨 주세요"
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
          data-count="comment"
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
      <BaseButton
        type="submit"
        data-testid="comment-submit"
        size="sm"
        :disabled="create.isPending.value"
        class="justify-self-end"
      >
        등록
      </BaseButton>
    </form>
  </div>
</template>
