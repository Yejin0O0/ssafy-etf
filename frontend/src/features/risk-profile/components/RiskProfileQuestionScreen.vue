<script setup lang="ts">
// 문항·제출 화면의 틀. 목업처럼 사이트 헤더 없이 이름과 [나가기]만 둔다
</script>

<template>
  <div class="min-h-svh bg-surface">
    <div class="mx-auto w-full max-w-5xl px-5 pt-5 pb-12 desktop:px-12 desktop:pt-8">
      <header class="flex items-center justify-between">
        <RouterLink to="/" class="text-18 text-ink desktop:text-20">
          <b class="font-extrabold">ssafy</b> ETF
        </RouterLink>
        <RouterLink to="/" class="text-15 text-ink hover:text-brand">← 나가기</RouterLink>
      </header>
      <slot />
    </div>
  </div>
</template>
