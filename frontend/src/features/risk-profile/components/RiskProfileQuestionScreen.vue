<script setup lang="ts">
// 테스트 문항·제출 화면의 틀. 몰입을 위해 전역 헤더 없이 이름과 나가는 링크만 둔다 (MVP-H03 예외)
withDefaults(defineProps<{ exitLabel?: string }>(), { exitLabel: '나가기' })
</script>

<template>
  <div class="min-h-svh bg-surface">
    <div class="mx-auto w-full max-w-5xl px-5 pt-5 pb-12 desktop:px-12 desktop:pt-8">
      <header class="flex items-center justify-between">
        <RouterLink to="/" class="text-18 text-ink desktop:text-20">
          <b class="font-extrabold">ssafy</b> ETF
        </RouterLink>
        <RouterLink to="/" class="text-15 text-ink hover:text-brand">← {{ exitLabel }}</RouterLink>
      </header>
      <slot />
    </div>
  </div>
</template>
