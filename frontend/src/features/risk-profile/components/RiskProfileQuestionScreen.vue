<script setup lang="ts">
// 문항·제출·결과 화면의 틀. 목업처럼 사이트 헤더 없이 이름과 홈으로 가는 링크만 둔다
withDefaults(defineProps<{ exitLabel?: string }>(), { exitLabel: '나가기' })
</script>

<template>
  <div class="min-h-svh bg-surface">
    <div class="mx-auto w-full max-w-5xl px-5 pt-5 pb-12 desktop:px-12 desktop:pt-8">
      <header class="flex items-center justify-between">
        <RouterLink to="/" class="text-18 text-ink desktop:text-20">
          <b class="font-extrabold">ssafy</b> ETF
        </RouterLink>
        <div class="flex items-center gap-5">
          <slot name="account" />
          <RouterLink to="/" class="text-15 text-ink hover:text-brand"
            >← {{ exitLabel }}</RouterLink
          >
        </div>
      </header>
      <slot />
    </div>
  </div>
</template>
