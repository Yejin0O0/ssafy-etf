<script setup lang="ts">
import { computed, reactive, ref } from 'vue'

import { ApiError, getErrorMessage, isRequestCanceled } from '@/shared/api'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseCheckbox from '@/shared/components/BaseCheckbox.vue'
import BaseInput from '@/shared/components/BaseInput.vue'

import { useKakaoSignup } from '../api/useKakaoSignup'
import { NICKNAME_RULE_MESSAGE, useNicknameField } from '../composables/useNicknameField'

// 카카오 첫 로그인의 닉네임 입력·필수 동의 (MVP-A01). 카카오 회원번호는 서버의 가입용 쿠키에만 있다
const props = defineProps<{ signupAttemptId: string }>()
const emit = defineEmits<{ 'signed-up': []; expired: [] }>()

const form = reactive({
  nickname: '',
  agreedToTerms: false,
  agreedToPrivacy: false,
  agreedToAge14: false,
})
const submitMessage = ref('')
const signupMutation = useKakaoSignup()
const {
  error: nicknameError,
  isAvailable: isNicknameAvailable,
  serverError: nicknameServerError,
  reject: rejectNickname,
} = useNicknameField(computed(() => form.nickname))

const canSubmit = computed(
  () =>
    isNicknameAvailable.value &&
    form.agreedToTerms &&
    form.agreedToPrivacy &&
    form.agreedToAge14 &&
    !signupMutation.isPending.value,
)

async function onSubmit() {
  if (!canSubmit.value) return
  submitMessage.value = ''
  const submitted = { signupAttemptId: props.signupAttemptId, ...form }
  try {
    await signupMutation.mutateAsync(submitted)
    emit('signed-up')
  } catch (error) {
    if (isRequestCanceled(error)) return
    const code = error instanceof ApiError ? error.code : null
    if (code === 'AUTH_KAKAO_SIGNUP_EXPIRED') emit('expired')
    else if (code === 'MEMBER_NICKNAME_DUPLICATED')
      rejectNickname(submitted.nickname, getErrorMessage(error))
    else submitMessage.value = getErrorMessage(error)
  }
}
</script>

<template>
  <form class="grid gap-6" novalidate @submit.prevent="onSubmit">
    <BaseInput
      v-model="form.nickname"
      label="닉네임"
      name="nickname"
      autocomplete="nickname"
      maxlength="10"
      :error="nicknameError"
      :hint="isNicknameAvailable ? '쓸 수 있는 닉네임이에요' : NICKNAME_RULE_MESSAGE"
      @input="nicknameServerError = ''"
    />
    <section class="grid gap-2" aria-label="필수 동의">
      <BaseCheckbox v-model="form.agreedToTerms" required>이용약관 동의</BaseCheckbox>
      <BaseCheckbox v-model="form.agreedToPrivacy" required>개인정보 수집·이용 동의</BaseCheckbox>
      <BaseCheckbox v-model="form.agreedToAge14" required>만 14세 이상이에요</BaseCheckbox>
    </section>
    <p v-if="submitMessage" role="alert" class="text-13 font-semibold text-caution">
      {{ submitMessage }}
    </p>
    <BaseButton size="lg" :disabled="!canSubmit" @click="onSubmit">가입하기</BaseButton>
  </form>
</template>
