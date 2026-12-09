<script setup lang="ts">
import { reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'

import { getErrorMessage, isRequestCanceled } from '@/shared/api'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseInput from '@/shared/components/BaseInput.vue'
import { useLogin } from '../api/useLogin'
import { authPagePath } from '../composables/returnTo'

const props = defineProps<{ returnTo?: string }>()
const emit = defineEmits<{ 'logged-in': []; 'kakao-start': [] }>()
const form = reactive({ email: '', password: '' })
const message = ref('')
const loginMutation = useLogin()
const { isPending } = loginMutation

function startKakao(event: MouseEvent) {
  if (!navigator.locks) {
    event.preventDefault()
    message.value =
      '이 브라우저에서는 카카오 로그인을 지원하지 않아요. 최신 Chrome이나 Edge를 이용해 주세요.'
    return
  }
  emit('kakao-start')
}

async function onSubmit() {
  if (isPending.value) return
  message.value = ''
  try {
    await loginMutation.mutateAsync({ ...form })
    emit('logged-in')
  } catch (error) {
    if (isRequestCanceled(error)) return
    message.value = getErrorMessage(error)
  }
}
</script>

<template>
  <div class="grid gap-6">
    <form class="grid gap-4" :aria-busy="isPending" @submit.prevent="onSubmit">
      <BaseInput
        v-model="form.email"
        label="이메일"
        name="email"
        type="email"
        autocomplete="username"
        required
      />
      <BaseInput
        v-model="form.password"
        label="비밀번호"
        name="password"
        type="password"
        autocomplete="current-password"
        required
      />
      <p v-if="message" role="alert" class="text-13 font-semibold text-caution">{{ message }}</p>
      <BaseButton type="submit" size="lg" :disabled="isPending">
        {{ isPending ? '로그인 중…' : '로그인' }}
      </BaseButton>
    </form>
    <!-- 카카오 인증은 SPA 라우터 대신 BE 주소로 브라우저를 이동시킨다 (routes.md) -->
    <a
      href="/api/v1/auth/oauth2/authorization/kakao"
      @click="startKakao"
      class="flex h-12 items-center justify-center rounded-lg border border-line bg-surface text-15 font-bold text-ink hover:border-brand-line focus-visible:outline-2 focus-visible:outline-focus"
      >카카오로 로그인</a
    >
    <div class="flex justify-center gap-6 text-14 text-ink-label">
      <RouterLink :to="authPagePath('/signup', props.returnTo)" class="hover:text-brand"
        >가입하기</RouterLink
      >
      <RouterLink to="/password/forgot" class="hover:text-brand">비밀번호 찾기</RouterLink>
    </div>
  </div>
</template>
