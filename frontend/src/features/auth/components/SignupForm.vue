<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'

import { ApiError, getErrorMessage } from '@/shared/api'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseCheckbox from '@/shared/components/BaseCheckbox.vue'
import BaseInput from '@/shared/components/BaseInput.vue'

import { useNicknameAvailability } from '../api/useNicknameAvailability'
import {
  useConfirmEmailVerification,
  useSendEmailVerification,
  useSignup,
} from '../api/useSignupMutations'
import { getSignupFormErrors } from '../composables/signupRules'

// 이메일 회원가입 (MVP-A01). 이메일 인증 → 비밀번호·닉네임·필수 동의 → 가입하면 바로 로그인 상태
const emit = defineEmits<{ 'signed-up': [] }>()

const form = reactive({
  email: '',
  code: '',
  password: '',
  passwordConfirm: '',
  nickname: '',
  agreedToTerms: false,
  agreedToPrivacy: false,
  agreedToAge14: false,
})
const isCodeSent = ref(false)
const verificationProof = ref<string | null>(null)
const emailMessage = ref('')
const codeMessage = ref('')
const submitMessage = ref('')
const nicknameServerError = ref('')

const sendCode = useSendEmailVerification()
const confirmCode = useConfirmEmailVerification()
const signupMutation = useSignup()

const nickname = computed(() => form.nickname)
const nicknameCheck = useNicknameAvailability(nickname)

/** 화면 규칙을 통과했는데 서버 규칙에 걸린 경우. 다시 시도해도 같으므로 입력을 고치라고 안내한다 */
const INVALID_INPUT_MESSAGE = '입력한 내용을 다시 확인해 주세요'
const NICKNAME_RULE_MESSAGE = '2~10자 한글·영문·숫자로 써 주세요'
const nicknameError = computed(() => {
  if (nicknameServerError.value) return nicknameServerError.value
  if (form.nickname && nicknameCheck.isError.value)
    return getErrorMessage(nicknameCheck.error.value)
  const result = nicknameCheck.data.value
  if (!form.nickname || !nicknameCheck.isSettled.value || !result || result.available) return ''
  return result.reason === 'DUPLICATED'
    ? getErrorMessage(new ApiError(409, 'MEMBER_NICKNAME_DUPLICATED', []))
    : NICKNAME_RULE_MESSAGE
})
const isNicknameAvailable = computed(
  () =>
    !!form.nickname &&
    nicknameCheck.isSettled.value &&
    nicknameCheck.data.value?.available === true &&
    !nicknameServerError.value,
)

const errors = computed(() =>
  getSignupFormErrors({
    email: form.email,
    verificationProof: verificationProof.value,
    password: form.password,
    passwordConfirm: form.passwordConfirm,
    isNicknameAvailable: isNicknameAvailable.value,
    agreedToTerms: form.agreedToTerms,
    agreedToPrivacy: form.agreedToPrivacy,
    agreedToAge14: form.agreedToAge14,
  }),
)

// 코드를 받은 뒤 이메일을 고치면 그 코드는 쓸 수 없으니 코드 받기부터 다시 한다
watch(
  () => form.email,
  () => {
    if (verificationProof.value !== null) return
    isCodeSent.value = false
    form.code = ''
    codeMessage.value = ''
  },
)

function onNicknameInput() {
  nicknameServerError.value = ''
}

async function onSendCode() {
  emailMessage.value = ''
  codeMessage.value = ''
  try {
    await sendCode.mutateAsync(form.email)
    isCodeSent.value = true
    form.code = ''
  } catch (error) {
    emailMessage.value =
      error instanceof ApiError && error.code === 'TOO_MANY_REQUESTS' && error.retryAfterSeconds
        ? `${error.retryAfterSeconds}초 뒤에 다시 받을 수 있어요`
        : getErrorMessage(error)
  }
}

async function onConfirmCode() {
  codeMessage.value = ''
  try {
    const { verificationProof: proof } = await confirmCode.mutateAsync({
      email: form.email,
      code: form.code,
    })
    verificationProof.value = proof ?? null
  } catch (error) {
    const message = getErrorMessage(error)
    codeMessage.value =
      error instanceof ApiError && error.remainingAttempts !== undefined
        ? `${message} (${error.remainingAttempts}번 더 시도할 수 있어요)`
        : message
  }
}

/** 증표가 무효가 되면 이메일 인증부터 다시 한다 */
function restartVerification(message: string) {
  verificationProof.value = null
  isCodeSent.value = false
  form.code = ''
  emailMessage.value = message
}

async function onSubmit() {
  if (!errors.value.canSubmit || signupMutation.isPending.value) return
  submitMessage.value = ''
  try {
    await signupMutation.mutateAsync({
      verificationProof: verificationProof.value!,
      password: form.password,
      nickname: form.nickname,
      agreedToTerms: form.agreedToTerms,
      agreedToPrivacy: form.agreedToPrivacy,
      agreedToAge14: form.agreedToAge14,
    })
    emit('signed-up')
  } catch (error) {
    const code = error instanceof ApiError ? error.code : null
    if (code === 'AUTH_VERIFICATION_PROOF_EXPIRED') restartVerification(getErrorMessage(error))
    else if (code === 'MEMBER_NICKNAME_DUPLICATED')
      nicknameServerError.value = getErrorMessage(error)
    else if (code === 'INVALID_INPUT') submitMessage.value = INVALID_INPUT_MESSAGE
    else submitMessage.value = getErrorMessage(error)
  }
}
</script>

<template>
  <form class="grid gap-6" novalidate @submit.prevent="onSubmit">
    <section class="grid gap-3" aria-label="이메일 인증">
      <div class="flex items-end gap-2">
        <div class="flex-1">
          <BaseInput
            v-model="form.email"
            label="이메일"
            name="email"
            type="email"
            autocomplete="email"
            :readonly="verificationProof !== null"
            :error="emailMessage"
            :hint="verificationProof ? '이메일 인증을 마쳤어요' : undefined"
          />
        </div>
        <BaseButton
          v-if="verificationProof === null"
          variant="secondary"
          size="lg"
          :disabled="!form.email || sendCode.isPending.value"
          @click="onSendCode"
          >{{ isCodeSent ? '코드 다시 받기' : '인증 코드 받기' }}</BaseButton
        >
      </div>
      <div v-if="isCodeSent && verificationProof === null" class="flex items-end gap-2">
        <div class="flex-1">
          <BaseInput
            v-model="form.code"
            label="인증 코드"
            name="code"
            inputmode="numeric"
            autocomplete="one-time-code"
            maxlength="6"
            :error="codeMessage"
            hint="메일로 받은 6자리 숫자를 넣어 주세요. 10분 동안 쓸 수 있어요"
          />
        </div>
        <BaseButton
          variant="secondary"
          size="lg"
          :disabled="form.code.length !== 6 || confirmCode.isPending.value"
          @click="onConfirmCode"
          >확인</BaseButton
        >
      </div>
    </section>

    <section class="grid gap-3" aria-label="계정 정보">
      <BaseInput
        v-model="form.password"
        label="비밀번호"
        name="password"
        type="password"
        autocomplete="new-password"
        :error="errors.password"
        hint="8~64자, 영문과 숫자를 함께 넣어 주세요. 특수문자는 넣어도 돼요"
      />
      <BaseInput
        v-model="form.passwordConfirm"
        label="비밀번호 확인"
        name="passwordConfirm"
        type="password"
        autocomplete="new-password"
        :error="errors.passwordConfirm"
      />
      <BaseInput
        v-model="form.nickname"
        label="닉네임"
        name="nickname"
        autocomplete="nickname"
        maxlength="10"
        :error="nicknameError"
        :hint="isNicknameAvailable ? '쓸 수 있는 닉네임이에요' : NICKNAME_RULE_MESSAGE"
        @input="onNicknameInput"
      />
    </section>

    <section class="grid gap-2" aria-label="필수 동의">
      <BaseCheckbox v-model="form.agreedToTerms" required>이용약관 동의</BaseCheckbox>
      <BaseCheckbox v-model="form.agreedToPrivacy" required>개인정보 수집·이용 동의</BaseCheckbox>
      <BaseCheckbox v-model="form.agreedToAge14" required>만 14세 이상이에요</BaseCheckbox>
    </section>

    <p v-if="submitMessage" role="alert" class="text-13 font-semibold text-caution">
      {{ submitMessage }}
    </p>
    <BaseButton
      size="lg"
      :disabled="!errors.canSubmit || signupMutation.isPending.value"
      @click="onSubmit"
      >가입하기</BaseButton
    >
  </form>
</template>
