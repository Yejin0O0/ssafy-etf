<script setup lang="ts">
import { onScopeDispose, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { PostForm, usePostDetail, useUpdatePost, type PostEtfTag } from '@/features/community'
import { ApiError, getErrorMessage } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'

// 게시글 수정 (MVP-C04). 회원 전용이라 비회원은 라우터가 로그인 화면으로 보내고, 본인 확인은 여기와 서버가 한다
const NAV = [{ to: '/community', label: '커뮤니티' }]
const FAILED = '게시글 수정에 실패했어요. 다시 시도해 주세요.'
const TAG_NOT_SELECTABLE = '이 ETF는 태그로 고를 수 없어요. 다른 ETF를 고르거나 태그를 빼 주세요.'

// 수정 화면에서 게시글 ID가 바뀌면 이 편집기를 새로 마운트한다.
const props = defineProps<{ postId: number }>()
const postId = props.postId
const router = useRouter()
const toast = useToast()
const {
  data: post,
  isFetching,
  isFetchedAfterMount,
  isError,
  error,
  refetch,
} = usePostDetail(postId, {
  fresh: true,
})
const update = useUpdatePost()
let active = true
onScopeDispose(() => (active = false))

const title = ref('')
const content = ref('')
const tag = ref<PostEtfTag | null>(null)
const isFilled = ref(false)
const submitError = ref<string>()
const tagError = ref<string>()

const isPostNotFound = (e: unknown) => e instanceof ApiError && e.code === 'POST_NOT_FOUND'
const isForbidden = (e: unknown) => e instanceof ApiError && e.code === 'FORBIDDEN'

function leaveForNotFound(e: unknown) {
  toast.show(getErrorMessage(e))
  router.replace('/community')
}

if (isNaN(postId)) leaveForNotFound(new ApiError(404, 'POST_NOT_FOUND', []))

watch(
  () => isError.value && isPostNotFound(error.value),
  (notFound) => notFound && leaveForNotFound(error.value),
  { immediate: true },
)

// 들어와서 새로 읽은 글로 한 번만 채운다. 그 뒤 다시 읽어도 쓰던 입력은 덮지 않는다. 본인 글이 아니면 상세로 보낸다
watch(
  [post, isFetching, isFetchedAfterMount, isError],
  ([value, fetching, refreshed, failed]) => {
    if (!value || fetching || !refreshed || failed || isFilled.value) return
    if (!value.isOwner) {
      router.replace(`/community/${value.id}`)
      return
    }
    title.value = value.title
    content.value = value.content
    tag.value = value.etfTicker
      ? { ticker: value.etfTicker, name: null, isDelisted: value.etfIsDelisted === true }
      : null
    isFilled.value = true
  },
  { immediate: true },
)

// 태그를 다시 고르거나 빼면 태그 안내를 지운다
watch(tag, () => (tagError.value = undefined))

const isTagRejected = (e: unknown) =>
  e instanceof ApiError &&
  e.errors.some(
    (fieldError) => fieldError.field === 'etfTicker' && fieldError.code === 'ETF_NOT_SELECTABLE',
  )

function submit(body: { title: string; content: string; etfTicker?: string | null }) {
  if (!active || !isFilled.value || update.isPending.value) return
  const submittedTicker = body.etfTicker ?? null
  submitError.value = undefined
  tagError.value = undefined
  update.mutate(
    { postId, body: { ...body, etfTicker: submittedTicker } },
    {
      // 뒤로 가기로 수정 화면에 돌아오지 않게 수정 자리를 상세로 바꾼다
      onSuccess: (saved) => {
        if (active) router.replace(`/community/${saved.id}`)
      },
      // 실패해도 입력과 태그는 그대로 둔다. 그사이 글이 삭제됐으면 상세와 같이 안내하고 목록으로 간다
      onError: (e) => {
        if (!active) return
        if (isPostNotFound(e)) leaveForNotFound(e)
        // 본인 글이 아니게 됐으면(다른 계정, 탈퇴) 다시 눌러도 안 되니 들어올 때처럼 글 화면으로 보낸다
        else if (isForbidden(e)) router.replace(`/community/${postId}`)
        else if (isTagRejected(e) && submittedTicker === (tag.value?.ticker ?? null))
          tagError.value = TAG_NOT_SELECTABLE
        else submitError.value = FAILED
      },
    },
  )
}
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <h1 class="text-24 font-black tracking-tighter text-ink desktop:text-30">글 수정</h1>
    <!-- 한 번 채운 뒤에는 뒤에서 다시 읽다 실패해도 폼을 그대로 둔다 -->
    <PostForm
      v-if="isFilled"
      v-model:title="title"
      v-model:content="content"
      v-model:tag="tag"
      class="mt-6"
      submit-label="저장"
      :is-submitting="update.isPending.value"
      :submit-error="submitError"
      :tag-error="tagError"
      @submit="submit"
    />
    <BaseErrorState v-else-if="isError && !isPostNotFound(error)" @retry="refetch()" />
    <div v-else class="grid gap-3 py-4">
      <BaseSkeleton shape="text" :lines="3" />
    </div>
  </AppLayout>
</template>
