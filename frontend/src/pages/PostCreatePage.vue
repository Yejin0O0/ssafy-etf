<script setup lang="ts">
import AppLayout from '@/shared/components/AppLayout.vue'

const NAV = [{ to: '/community', label: '커뮤니티' }]
</script>

<template>
  <AppLayout :nav="NAV" tone="page">
    <h1 class="text-24 font-black tracking-tighter text-ink desktop:text-30">글쓰기</h1>
  </AppLayout>
</template>
