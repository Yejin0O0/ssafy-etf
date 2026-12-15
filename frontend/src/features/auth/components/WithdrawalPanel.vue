<script setup lang="ts">
import { computed, ref } from 'vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseDialog from '@/shared/components/BaseDialog.vue'
import BaseInput from '@/shared/components/BaseInput.vue'
import { ApiError, getErrorMessage, isRequestCanceled } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import { useWithdrawal } from '../api/useWithdrawal'

// 이메일 계정은 비밀번호를 다시 입력하고, 카카오 계정은 확인 버튼만 누른다 (MVP-A06)
const props = withDefaults(defineProps<{ loginType?: 'EMAIL' | 'KAKAO' }>(), {
  loginType: 'EMAIL',
})
const emit = defineEmits<{ withdrawn: [] }>()
const PASSWORD_ERRORS = new Set(['MEMBER_WITHDRAWAL_PASSWORD_MISMATCH', 'MEMBER_WITHDRAWAL_LOCKED'])
const isKakao = computed(() => props.loginType === 'KAKAO')
const password = ref('')
const open = ref(false)
const error = ref('')
const toast = useToast()
// 계정이 바뀌면 화면이 새 계정 목록으로 옮겨 가므로 패널 밖의 토스트로 안내한다
const withdrawal = useWithdrawal(
  () => emit('withdrawn'),
  () => toast.show('로그인 상태가 바뀌어 탈퇴하지 않았어요. 탈퇴하려면 다시 확인해 주세요.'),
)
const pending = withdrawal.isPending
const canSubmit = computed(
  () => !pending.value && (isKakao.value || password.value.trim().length > 0),
)
function setOpen(value: boolean) {
  if (pending.value) return
  open.value = value
  password.value = ''
  error.value = ''
}
async function submit() {
  if (!canSubmit.value) return
  error.value = ''
  try {
    await withdrawal.mutateAsync(isKakao.value ? undefined : { password: password.value })
    open.value = false
  } catch (cause) {
    if (isRequestCanceled(cause)) return
    // 비밀번호 불일치와 시도 잠금만 입력 옆에 안내하고, 다른 사유는 비밀번호 문제로 보이지 않게 한다
    error.value =
      cause instanceof ApiError && PASSWORD_ERRORS.has(cause.code)
        ? getErrorMessage(cause)
        : '탈퇴를 완료하지 못했어요. 잠시 후 다시 시도해 주세요.'
  } finally {
    password.value = ''
  }
}
</script>

<template>
  <section
    class="rounded-2xl border border-line bg-surface p-6 desktop:p-8"
    aria-labelledby="withdrawal-title"
  >
    <p class="text-13 font-bold text-ink-mute">계정 관리</p>
    <h2 id="withdrawal-title" class="mt-2 text-20 font-extrabold text-ink">회원 탈퇴</h2>
    <p class="mt-3 text-15 leading-relaxed text-ink-body">
      계정을 삭제하기 전에 남는 정보와 삭제되는 정보를 확인해 주세요.
    </p>
    <BaseButton class="mt-5" variant="secondary" @click="setOpen(true)">탈퇴 안내 확인</BaseButton>
    <BaseDialog
      :is-open="open"
      title="정말 탈퇴하시겠어요?"
      description="탈퇴한 계정은 복구할 수 없어요."
      @update:is-open="setOpen"
    >
      <form class="mt-5 grid gap-5" :aria-busy="pending" @submit.prevent="submit">
        <div class="rounded-xl bg-sunken p-4 text-14 leading-relaxed text-ink-body">
          <p class="font-bold text-ink">
            계정, 투자 성향 테스트 결과, 관심 ETF, 팔로우 관계가 바로 삭제돼요.
          </p>
          <p class="mt-2">
            작성한 글과 댓글은 ‘탈퇴한 회원’으로 남으며, 탈퇴 후 수정하거나 삭제할 수 없어요.
          </p>
          <p class="mt-2">
            모든 기기에서 로그인이 종료돼요.
            {{
              isKakao
                ? '카카오 계정과의 연결 해제를 요청해요.'
                : '같은 이메일로 다시 가입할 수 있어요.'
            }}
          </p>
        </div>
        <BaseInput
          v-if="!isKakao"
          v-model="password"
          label="현재 비밀번호"
          type="password"
          autocomplete="current-password"
          :disabled="pending"
          :error="error"
        />
        <p
          v-if="error"
          role="alert"
          :class="isKakao ? 'text-13 font-semibold text-caution' : 'sr-only'"
        >
          {{ error }}
        </p>
        <div class="flex flex-wrap justify-end gap-2">
          <BaseButton variant="secondary" :disabled="pending" @click="setOpen(false)"
            >취소</BaseButton
          >
          <BaseButton variant="danger" type="submit" :disabled="!canSubmit">{{
            pending ? '탈퇴 처리 중…' : '탈퇴하기'
          }}</BaseButton>
        </div>
      </form>
    </BaseDialog>
  </section>
</template>
