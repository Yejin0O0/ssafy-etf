<script setup lang="ts">
import BaseButton from './BaseButton.vue'
import BaseDialog from './BaseDialog.vue'

defineProps<{
  /** 왜 로그인이 필요한지. 예: '로그인하면 관심 ETF에 담을 수 있어요.' */
  reason: string
}>()

const isOpen = defineModel<boolean>('isOpen', { required: true })
const emit = defineEmits<{ login: [] }>()

function login() {
  isOpen.value = false
  emit('login')
}
</script>

<template>
  <BaseDialog v-model:is-open="isOpen" title="로그인이 필요해요" :description="reason">
    <template #actions>
      <BaseButton variant="secondary" size="sm" @click="isOpen = false">취소</BaseButton>
      <BaseButton size="sm" @click="login">로그인</BaseButton>
    </template>
  </BaseDialog>
</template>
