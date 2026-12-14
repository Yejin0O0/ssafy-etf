<script setup lang="ts">
import { computed, ref, useId, watch } from 'vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseInput from '@/shared/components/BaseInput.vue'
import { normalizeUserText, userTextLength } from '@/shared/format'
import type { PostCreateRequest } from '../api/communityApi'
import { POST_CONTENT_MAX_LENGTH, POST_TITLE_MAX_LENGTH, postInputError } from '../postInput'
import PostEtfTagPicker, { type PostEtfTag } from './PostEtfTagPicker.vue'

/**
 * 글 작성·수정 입력 (MVP-C03·C04). 제목·본문은 공통 규칙으로 정리한 값으로 검사하고 보낸다.
 * 요청 결과(버튼 비활성, 실패 문구, 태그 안내)는 화면이 정해서 내려준다. 입력은 실패해도 지우지 않는다.
 */
const props = defineProps<{
  submitLabel: string
  isSubmitting: boolean
  /** 일반 실패 문구 */
  submitError?: string
  /** 서버가 태그를 거절했을 때의 안내. 태그를 바꾸면 화면이 지운다 */
  tagError?: string
}>()

const emit = defineEmits<{
  submit: [value: PostCreateRequest]
}>()

const title = defineModel<string>('title', { required: true })
const content = defineModel<string>('content', { required: true })
const tag = defineModel<PostEtfTag | null>('tag', { required: true })

const contentId = useId()
/** 한 번 등록을 눌러 본 뒤에만 입력 안내를 보여준다 */
const touched = ref(false)
const titleError = computed(() => (touched.value ? postInputError('title', title.value) : null))
const contentError = computed(() =>
  touched.value ? postInputError('content', content.value) : null,
)

const titleCount = computed(() => userTextLength(normalizeUserText(title.value)))
const contentCount = computed(() => userTextLength(normalizeUserText(content.value)))
const format = (n: number) => n.toLocaleString('ko-KR')

// 입력이 고쳐지면 다시 처음 상태로 둔다: 안내는 다음 등록 때 다시 판단한다
watch([title, content], () => {
  if (!postInputError('title', title.value) && !postInputError('content', content.value)) {
    touched.value = false
  }
})

function submit() {
  if (props.isSubmitting) return
  touched.value = true
  if (postInputError('title', title.value) || postInputError('content', content.value)) return
  emit('submit', {
    title: normalizeUserText(title.value),
    content: normalizeUserText(content.value),
    etfTicker: tag.value?.ticker ?? null,
  })
}
</script>

<template>
  <form class="grid gap-6" novalidate @submit.prevent="submit">
    <div class="grid gap-1">
      <BaseInput
        v-model="title"
        name="title"
        label="제목"
        autocomplete="off"
        :error="titleError ?? undefined"
      />
      <p
        data-count="title"
        :class="[
          'justify-self-end text-12',
          titleCount > POST_TITLE_MAX_LENGTH ? 'font-bold text-caution' : 'text-ink-mute',
        ]"
      >
        {{ format(titleCount) }}/{{ format(POST_TITLE_MAX_LENGTH) }}
      </p>
    </div>

    <div class="grid gap-1.5">
      <label :for="contentId" class="text-13 font-bold text-ink-label">본문</label>
      <textarea
        :id="contentId"
        v-model="content"
        name="content"
        rows="12"
        :aria-invalid="contentError ? true : undefined"
        :aria-describedby="contentError ? `${contentId}-error` : undefined"
        :class="[
          'resize-y rounded-lg border-2 px-4 py-3 text-15 leading-relaxed text-ink outline-none transition duration-200 ease-soft',
          contentError
            ? 'border-caution bg-caution-soft'
            : 'border-transparent bg-sunken focus:border-focus focus:bg-surface',
        ]"
      />
      <div class="flex items-start justify-between gap-3">
        <p
          v-if="contentError"
          :id="`${contentId}-error`"
          data-error
          class="text-13 font-semibold text-caution"
        >
          {{ contentError }}
        </p>
        <p
          data-count="content"
          :class="[
            'ml-auto text-12',
            contentCount > POST_CONTENT_MAX_LENGTH ? 'font-bold text-caution' : 'text-ink-mute',
          ]"
        >
          {{ format(contentCount) }}/{{ format(POST_CONTENT_MAX_LENGTH) }}
        </p>
      </div>
    </div>

    <PostEtfTagPicker v-model="tag" :error="tagError" />

    <div class="grid gap-2">
      <p v-if="submitError" role="alert" class="text-14 font-semibold text-caution">
        {{ submitError }}
      </p>
      <BaseButton type="submit" :disabled="isSubmitting" class="justify-self-end">
        {{ submitLabel }}
      </BaseButton>
    </div>
  </form>
</template>
