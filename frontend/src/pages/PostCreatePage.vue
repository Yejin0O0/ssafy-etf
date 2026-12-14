<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import {
  PostForm,
  useCreatePost,
  type PostCreateRequest,
  type PostEtfTag,
} from '@/features/community'
import { useAuthStore } from '@/features/auth'
import { ApiError } from '@/shared/api'
import AppLayout from '@/shared/components/AppLayout.vue'

// 게시글 작성 (MVP-C03). 회원 전용이라 비회원은 라우터가 로그인 화면으로 보낸다
const NAV = [{ to: '/community', label: '커뮤니티' }]
const FAILED = '게시글 등록에 실패했어요. 다시 시도해 주세요.'
const TAG_NOT_SELECTABLE = '이 ETF는 태그로 고를 수 없어요. 다른 ETF를 고르거나 태그를 빼 주세요.'

const router = useRouter()
const create = useCreatePost()
const auth = useAuthStore()
// 이 초안을 쓰기 시작한 계정. 회원 전용 화면이라 여기에 오면 로그인이 복원되어 있다
const author = auth.memberId

const title = ref('')
const content = ref('')
const tag = ref<PostEtfTag | null>(null)
const submitError = ref<string>()
const tagError = ref<string>()

// 태그를 다시 고르거나 빼면 태그 안내를 지운다
watch(tag, () => (tagError.value = undefined))

const isTagRejected = (error: unknown) =>
  error instanceof ApiError &&
  error.errors.some((e) => e.field === 'etfTicker' && e.code === 'ETF_NOT_SELECTABLE')

function submit(body: PostCreateRequest) {
  // 다른 탭의 로그인으로 다른 계정이 되었으면 이전 계정의 초안을 새 계정 글로 올리지 않는다.
  // 화면은 계정 전환 이동(useAccountSwitchNavigation)이 옮긴다
  if (author && auth.memberId && auth.memberId !== author) return
  submitError.value = undefined
  tagError.value = undefined
  create.mutate(body, {
    // 뒤로 가기로 빈 글쓰기 화면에 돌아와 같은 글을 또 쓰지 않게 글쓰기 자리를 상세로 바꾼다
    onSuccess: (post) => router.replace(`/community/${post.id}`),
    // 실패해도 입력과 태그는 그대로 둔다. 태그가 거절되면 일반 실패 문구 대신 태그 안내를 보여준다
    onError: (error) => {
      // 응답을 기다리는 동안 태그를 바꿨으면 거절된 태그는 이미 없으니 일반 실패로 다시 누르게 한다
      if (isTagRejected(error) && body.etfTicker === tag.value?.ticker) {
        tagError.value = TAG_NOT_SELECTABLE
      } else {
        submitError.value = FAILED
      }
    },
  })
}
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <h1 class="text-24 font-black tracking-tighter text-ink desktop:text-30">글쓰기</h1>
    <PostForm
      v-model:title="title"
      v-model:content="content"
      v-model:tag="tag"
      class="mt-6"
      submit-label="등록"
      :is-submitting="create.isPending.value"
      :submit-error="submitError"
      :tag-error="tagError"
      @submit="submit"
    />
  </AppLayout>
</template>
