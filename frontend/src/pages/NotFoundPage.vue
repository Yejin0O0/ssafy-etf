<script setup lang="ts">
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseEmptyState from '@/shared/components/BaseEmptyState.vue'
</script>

<template>
  <AppLayout tone="page">
    <div class="mx-auto max-w-md py-10">
      <BaseEmptyState
        title="페이지를 찾을 수 없어요"
        description="주소가 바뀌었거나 없는 ETF일 수 있어요."
      >
        <template #action>
          <RouterLink
            to="/"
            class="inline-flex h-11 items-center rounded-lg bg-ink px-5 text-15 font-bold text-white hover:opacity-90 focus-visible:outline-2 focus-visible:outline-offset-3 focus-visible:outline-focus"
          >
            메인으로
          </RouterLink>
        </template>
      </BaseEmptyState>
    </div>
  </AppLayout>
</template>
