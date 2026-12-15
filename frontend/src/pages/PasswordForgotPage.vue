<script setup lang="ts">
import { PasswordForgotForm } from '@/features/auth'
import AppLayout from '@/shared/components/AppLayout.vue'
</script>

<template>
  <AppLayout tone="page">
    <div class="mx-auto grid w-full max-w-md gap-6">
      <h1 class="text-24 font-black tracking-tighter text-ink desktop:text-30">비밀번호 찾기</h1>
      <PasswordForgotForm />
    </div>
  </AppLayout>
</template>
