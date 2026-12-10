<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { ApiError, getErrorMessage, isRequestCanceled } from '@/shared/api'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseInput from '@/shared/components/BaseInput.vue'
import { useResetPassword } from '../api/usePasswordReset'
import { isValidPassword } from '../composables/signupRules'

// 새 비밀번호 규칙은 가입과 같다(MVP-A01). 이메일과 같은지는 화면이 이메일을 모르므로 서버가 확인한다
const props = defineProps<{ token?: string }>()
const emit = defineEmits<{ reset: [] }>()

const EXPIRED_MESSAGE = getErrorMessage(new ApiError(410, 'AUTH_PASSWORD_RESET_EXPIRED', []))
const RULE_MESSAGE = '8~64자, 영문과 숫자를 함께 넣어 주세요'
const form = reactive({ newPassword: '', newPasswordConfirm: '' })
const message = ref('')
const isExpired = ref(!props.token)
const resetMutation = useResetPassword()
const { isPending } = resetMutation

const isValid = computed(() => isValidPassword(form.newPassword, ''))
const passwordError = computed(() =>
  form.newPassword && !isValid.value ? RULE_MESSAGE : undefined,
)
const confirmError = computed(() =>
  form.newPasswordConfirm && form.newPasswordConfirm !== form.newPassword
    ? '비밀번호가 같지 않아요'
    : undefined,
)
const canSubmit = computed(
  () => isValid.value && form.newPasswordConfirm === form.newPassword && !isPending.value,
)

async function onSubmit() {
  if (!canSubmit.value || !props.token) return
  message.value = ''
  try {
    await resetMutation.mutateAsync({ token: props.token, newPassword: form.newPassword })
    emit('reset')
  } catch (error) {
    if (isRequestCanceled(error)) return
    const code = error instanceof ApiError ? error.code : null
    if (code === 'AUTH_PASSWORD_RESET_EXPIRED') isExpired.value = true
    else if (code === 'INVALID_INPUT')
      message.value = `${RULE_MESSAGE}. 이메일과 다른 비밀번호를 써 주세요`
    else message.value = getErrorMessage(error)
  }
}
</script>

<template>
  <div v-if="isExpired" class="grid gap-4" role="alert">
    <p class="text-15 font-semibold text-ink">
      {{ EXPIRED_MESSAGE }}
    </p>
    <RouterLink
      to="/password/forgot"
      class="flex h-12 items-center justify-center rounded-lg bg-ink text-15 font-bold text-white hover:opacity-90 focus-visible:outline-2 focus-visible:outline-focus"
      >비밀번호 찾기</RouterLink
    >
  </div>
  <form v-else class="grid gap-4" :aria-busy="isPending" @submit.prevent="onSubmit">
    <BaseInput
      v-model="form.newPassword"
      label="새 비밀번호"
      name="newPassword"
      type="password"
      autocomplete="new-password"
      :error="passwordError"
      hint="8~64자, 영문과 숫자를 함께 넣어 주세요. 특수문자는 넣어도 돼요"
      required
    />
    <BaseInput
      v-model="form.newPasswordConfirm"
      label="새 비밀번호 확인"
      name="newPasswordConfirm"
      type="password"
      autocomplete="new-password"
      :error="confirmError"
      required
    />
    <p v-if="message" role="alert" class="text-13 font-semibold text-caution">{{ message }}</p>
    <BaseButton type="submit" size="lg" :disabled="!canSubmit">
      {{ isPending ? '바꾸는 중…' : '비밀번호 바꾸기' }}
    </BaseButton>
  </form>
</template>
