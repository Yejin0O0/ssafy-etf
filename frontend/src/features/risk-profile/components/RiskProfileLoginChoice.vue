<script setup lang="ts">
import BaseButton from '@/shared/components/BaseButton.vue'

// 지워진 로그인을 복원하지 못했을 때 로그인할지 비회원으로 할지 고르게 한다.
// 시작 화면(#153)과 제출(#190)이 같이 쓴다. 고르기 전에는 비회원으로 시작하거나 제출하지 않는다
defineEmits<{ login: []; continueAsGuest: [] }>()
</script>

<template>
  <div data-testid="test-login-choice" role="alert" class="rounded-xl border border-line p-5">
    <p class="text-15 font-bold text-ink">로그인이 풀렸어요</p>
    <p class="mt-1 text-14 text-ink-body">
      로그인하면 결과가 계정에 저장돼요. 비회원으로 하면 이 탭에만 남아요.
    </p>
    <div class="mt-4 flex flex-wrap gap-2">
      <BaseButton @click="$emit('login')">로그인 후 진행</BaseButton>
      <BaseButton variant="secondary" @click="$emit('continueAsGuest')">비회원으로 계속</BaseButton>
    </div>
  </div>
</template>
