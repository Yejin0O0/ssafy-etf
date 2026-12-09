<script setup lang="ts">
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseEmptyState from '@/shared/components/BaseEmptyState.vue'

// 투자 스타일 테스트 자리 (MVP-T01~T04 전까지). 홈 랜딩의 서브 버튼이 없는 화면으로 가지 않게 한다
const NAV = [{ to: '/community', label: '커뮤니티' }]
</script>

<template>
  <AppLayout :nav="NAV" fill>
    <div data-testid="test-pending" class="mx-auto my-auto w-full max-w-md">
      <BaseEmptyState
        title="투자 스타일 테스트를 준비 중이에요"
        description="곧 몇 가지 질문으로 나에게 맞는 투자 스타일을 알려 드릴게요."
      >
        <template #action>
          <RouterLink
            to="/"
            class="inline-flex h-11 items-center rounded-lg bg-ink px-5 text-15 font-bold text-white hover:opacity-90 focus-visible:outline-2 focus-visible:outline-offset-3 focus-visible:outline-focus"
          >
            홈으로
          </RouterLink>
        </template>
      </BaseEmptyState>
    </div>
  </AppLayout>
</template>
