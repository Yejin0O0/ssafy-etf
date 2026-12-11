<script setup lang="ts">
import { ref } from 'vue'

import { getErrorMessage, isRequestCanceled } from '@/shared/api'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseInput from '@/shared/components/BaseInput.vue'
import { useRequestPasswordReset } from '../api/usePasswordReset'

// 가입 여부를 드러내지 않도록 서버는 언제나 같은 202로 답하고, 화면도 같은 안내를 보여준다 (MVP-A04)
const email = ref('')
const message = ref('')
const isSent = ref(false)
const requestMutation = useRequestPasswordReset()
const { isPending } = requestMutation

async function onSubmit() {
  if (isPending.value) return
  message.value = ''
  try {
    await requestMutation.mutateAsync(email.value)
    isSent.value = true
  } catch (error) {
    if (isRequestCanceled(error)) return
    message.value = getErrorMessage(error)
  }
}
</script>

<template>
  <div v-if="isSent" class="grid gap-2" role="status">
    <p class="text-17 font-bold text-ink">메일을 보냈어요</p>
    <p class="text-14 text-ink-label">
      메일의 링크에서 새 비밀번호를 정해 주세요. 링크는 30분 동안 한 번만 쓸 수 있어요.
    </p>
    <p class="text-13 text-ink-mute">메일이 안 보이면 스팸함을 확인해 주세요</p>
  </div>
  <form v-else class="grid gap-4" :aria-busy="isPending" @submit.prevent="onSubmit">
    <BaseInput
      v-model="email"
      label="이메일"
      name="email"
      type="email"
      autocomplete="username"
      hint="가입한 이메일로 비밀번호 재설정 링크를 보내요"
      required
    />
    <p v-if="message" role="alert" class="text-13 font-semibold text-caution">{{ message }}</p>
    <BaseButton type="submit" size="lg" :disabled="isPending">
      {{ isPending ? '보내는 중…' : '재설정 메일 받기' }}
    </BaseButton>
  </form>
</template>
