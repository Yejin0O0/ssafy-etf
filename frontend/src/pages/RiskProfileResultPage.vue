<script setup lang="ts">
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseEmptyState from '@/shared/components/BaseEmptyState.vue'

// 테스트 결과 자리 (MVP-T05 전까지). 제출 뒤 없는 화면으로 가지 않게 한다
const NAV = [{ to: '/community', label: '커뮤니티' }]
</script>

<template>
  <AppLayout :nav="NAV" fill>
    <div data-testid="result-pending" class="mx-auto my-auto w-full max-w-md">
      <BaseEmptyState
        title="결과 화면을 준비 중이에요"
        description="곧 내 투자 스타일과 맞는 ETF 후보를 보여 드릴게요."
      >
        <template #action>
          <BaseButton to="/test">다시 하기</BaseButton>
        </template>
      </BaseEmptyState>
    </div>
  </AppLayout>
</template>
