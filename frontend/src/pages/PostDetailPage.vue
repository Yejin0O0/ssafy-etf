<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError, getErrorMessage, isRequestCanceled } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseBadge from '@/shared/components/BaseBadge.vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseDialog from '@/shared/components/BaseDialog.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import LoginPromptDialog from '@/shared/components/LoginPromptDialog.vue'
import { formatPostDate } from '@/shared/format'
import { useAuthStore } from '@/features/auth'
import {
  CommentForm,
  CommentList,
  PostAuthor,
  communityKeys,
  useDeletePost,
  usePostDetail,
  type PostDetailItem,
} from '@/features/community'
import { useFollowMember } from '@/features/member'

const router = useRouter()
const route = useRoute()
const toast = useToast()
const auth = useAuthStore()
const postId = computed(() => Number(route.params.postId))

if (isNaN(postId.value)) {
  toast.show(getErrorMessage(new ApiError(404, 'POST_NOT_FOUND', [])))
  router.replace('/community')
}

const { data: post, isPending, isError, error, refetch } = usePostDetail(postId)

const isNotFound = (e: unknown) => e instanceof ApiError && e.code === 'POST_NOT_FOUND'
const isPostNotFound = computed(() => isError.value && isNotFound(error.value))

// RouterView는 같은 상세 화면을 다른 글에 재사용한다(뒤로 가기 등). 글이 바뀔 때마다 화면 번호를 올려
// 앞 글의 확인창과 늦게 온 삭제 결과가 새 글 화면을 바꾸지 않게 한다
const screen = ref(0)

// 삭제 결과를 이미 안내한 화면. 지운 상세를 다시 불러 404가 와도 '찾을 수 없는 글'을 또 안내하지 않는다
const deletedScreen = ref<number | null>(null)

function leaveMissingPost() {
  if (deletedScreen.value === screen.value) return
  deletedScreen.value = screen.value
  toast.show(getErrorMessage(new ApiError(404, 'POST_NOT_FOUND', [])))
  router.replace('/community')
}

watch(
  isPostNotFound,
  (val) => {
    if (val) leaveMissingPost()
  },
  { immediate: true },
)

// 작성자 팔로우(MVP-C18). 회원 페이지 버튼과 같은 동작이고, 응답을 받으면 이 글 상세에 반영한다
const { follow, toggleFollow } = useFollowMember<PostDetailItem>({
  queryKey: () => communityKeys.detail(postId.value),
  apply: (old, result) => ({ ...old, authorFollowing: result.following }),
})
const { isPending: isFollowPending, isError: isFollowFailed } = follow
// 본인 글과 탈퇴한 작성자의 글에는 두지 않는다. 회원에게는 서버가 둘 수 없는 글이면 authorFollowing을 null로 준다
const canFollowAuthor = computed(() => {
  const value = post.value
  if (!value || value.authorMemberId == null || value.isOwner) return false
  return !auth.isLoggedIn || value.authorFollowing != null
})
const isLoginPromptOpen = ref(false)

function followAuthor() {
  const value = post.value
  if (!value || value.authorMemberId == null) return
  if (!auth.isLoggedIn) {
    isLoginPromptOpen.value = true
    return
  }
  if (value.authorFollowing == null) return
  toggleFollow(value.authorMemberId, value.authorFollowing)
}

// 로그인 뒤 같은 글 상세로 돌아온다(MVP-A03). 팔로우는 이어서 하지 않는다
function goToLogin() {
  router.push({ path: '/login', query: { returnTo: route.fullPath } })
}

// 글 삭제(MVP-C05). 확인창에서 확인해야 지우고, 지우면 목록으로 이동한다
const deletion = useDeletePost()
const deletingScreen = ref<number | null>(null)
const isDeleting = computed(() => deletion.isPending.value && deletingScreen.value === screen.value)
const isDeleteDialogOpen = ref(false)
// 확인창을 연 글. 확인할 때 지금 경로의 글이 아니라 이 글만 지운다
const deleteTargetId = ref<number | null>(null)

watch(postId, () => {
  screen.value++
  isDeleteDialogOpen.value = false
  deleteTargetId.value = null
  follow.reset()
  isLoginPromptOpen.value = false
})

function openDeleteDialog() {
  deleteTargetId.value = postId.value
  isDeleteDialogOpen.value = true
}

// 요청 중에는 창을 닫지 않는다. 닫아도 삭제는 멈추지 않아 취소한 것처럼 보이면 안 된다
function setDeleteDialogOpen(open: boolean) {
  if (!open && isDeleting.value) return
  isDeleteDialogOpen.value = open
}

function confirmDelete() {
  const target = deleteTargetId.value
  if (target === null || target !== postId.value) return
  const requestScreen = screen.value
  deletingScreen.value = requestScreen
  deletion.mutate(target, {
    onSuccess: () => {
      // 캐시 정리는 useDeletePost가 이미 했다. 화면이 다른 글로 바뀌었으면 그 화면은 건드리지 않는다
      if (screen.value !== requestScreen) return
      deletedScreen.value = requestScreen
      isDeleteDialogOpen.value = false
      router.replace('/community')
    },
    onError: (e) => {
      if (screen.value !== requestScreen) return
      isDeleteDialogOpen.value = false
      // 요청 중 로그인이 바뀌었다. 새 로그인 화면에 앞 계정의 결과를 안내하지 않는다
      if (isRequestCanceled(e)) return
      toast.show(getErrorMessage(e))
      // 다른 탭 등에서 이미 지워졌다(MVP-C05~C09 공통)
      if (isNotFound(e)) {
        deletedScreen.value = requestScreen
        router.replace('/community')
      }
    },
  })
}
</script>

<template>
  <AppLayout tone="page">
    <div v-if="isPending" class="grid gap-3 py-4">
      <BaseSkeleton shape="text" :lines="3" />
    </div>

    <article v-else-if="post">
      <header class="border-b border-line-soft pb-4">
        <h1 class="text-20 font-black tracking-tighter text-ink desktop:text-24">
          {{ post.title }}
        </h1>

        <div class="mt-2 flex flex-wrap items-center gap-2 text-12 text-ink-mute">
          <PostAuthor
            :member-id="post.authorMemberId"
            :nickname="post.authorNickname"
            :character-type="post.characterType"
          />
          <span aria-hidden="true">·</span>
          <time :datetime="post.createdAt">{{ formatPostDate(post.createdAt) }}</time>
          <span v-if="post.updatedAt" class="text-ink-mute">(수정됨)</span>
          <!-- 주 버튼은 댓글 등록 버튼이라 보조 모양으로 둔다(디자인 시스템: 주 버튼은 한 화면에 하나) -->
          <BaseButton
            v-if="canFollowAuthor"
            data-testid="follow-button"
            class="ml-auto shrink-0"
            variant="secondary"
            size="sm"
            :disabled="isFollowPending"
            @click="followAuthor"
          >
            {{ auth.isLoggedIn && post.authorFollowing ? '팔로잉' : '팔로우' }}
          </BaseButton>
        </div>
        <p v-if="canFollowAuthor && isFollowFailed" role="alert" class="mt-2 text-13 text-caution">
          잠시 후 다시 시도해 주세요
        </p>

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

      <!-- 탈퇴한 회원의 글은 누구도 수정·삭제할 수 없다 (MVP-C02, MVP-A06) -->
      <div
        v-if="post.isOwner && post.authorNickname != null"
        class="flex gap-2 border-t border-line-soft pt-4"
      >
        <RouterLink
          :to="`/community/${post.id}/edit`"
          data-testid="edit-button"
          class="text-14 text-ink-mute hover:text-ink"
        >
          수정
        </RouterLink>
        <!-- MVP-C05 구현 전 자리 표시 -->
        <button
          type="button"
          data-testid="delete-button"
          class="text-14 text-ink-mute hover:text-caution"
          @click="openDeleteDialog"
        >
          삭제
        </button>
      </div>

      <BaseDialog
        :is-open="isDeleteDialogOpen"
        title="글을 삭제할까요?"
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
          <BaseButton size="sm" :disabled="isDeleting" @click="confirmDelete">삭제</BaseButton>
        </template>
      </BaseDialog>

      <LoginPromptDialog
        v-model:is-open="isLoginPromptOpen"
        reason="로그인하면 회원을 팔로우할 수 있어요."
        @login="goToLogin"
      />

      <footer class="mt-8 rounded-xl bg-page px-4 py-3 text-13 text-ink-mute">
        작성자 개인 의견이에요. 최종 판단은 직접 해주세요.
      </footer>

      <CommentList :post-id="post.id" class="mt-8" @post-not-found="leaveMissingPost" />
      <CommentForm :key="post.id" :post-id="post.id" />
    </article>

    <!-- 글을 한 번 읽은 뒤에는 다시 읽다 실패해도 글과 쓰던 댓글을 그대로 둔다 -->
    <BaseErrorState v-else-if="isError && !isPostNotFound" @retry="refetch()" />
  </AppLayout>
</template>
