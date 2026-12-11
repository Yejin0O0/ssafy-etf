<script setup lang="ts">
import BaseButton from '@/shared/components/BaseButton.vue'
import type { SubmitFailure } from '../composables/useRiskProfileTest'

// 제출 실패 안내. 응답을 못 받았으면 [다시 보내기], 이 시도로 더 할 수 없으면 [다시 하기] (MVP-T04 보충)
defineProps<{ failure: SubmitFailure }>()
defineEmits<{ resend: []; restart: [] }>()
</script>

<template>
  <section role="alert" class="grid min-h-96 place-items-center text-center">
    <div>
      <p class="text-18 font-bold text-ink">{{ failure.message }}</p>
      <BaseButton
        v-if="failure.action === 'resend'"
        class="mt-6"
        size="lg"
        @click="$emit('resend')"
      >
        다시 보내기
      </BaseButton>
      <BaseButton v-else class="mt-6" size="lg" @click="$emit('restart')">다시 하기</BaseButton>
    </div>
  </section>
</template>
