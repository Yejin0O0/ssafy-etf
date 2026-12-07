<script setup lang="ts">
import peekLine from '@/assets/characters/peek-line.webp'

import BaseButton from './BaseButton.vue'

withDefaults(
  defineProps<{
    title?: string
    message?: string
  }>(),
  { title: '불러오지 못했어요', message: '잠시 후 다시 시도해주세요.' },
)

defineEmits<{ retry: [] }>()
</script>

<template>
  <div
    role="alert"
    class="grid justify-items-center gap-1.5 rounded-xl border border-caution-line bg-caution-soft px-5 py-8 text-center"
  >
    <img :src="peekLine" alt="" aria-hidden="true" class="w-24" />
    <b class="text-16 font-extrabold tracking-tight text-ink">{{ title }}</b>
    <p class="text-14 text-ink-body">{{ message }}</p>
    <BaseButton variant="secondary" size="sm" class="mt-2.5" @click="$emit('retry')">
      다시 시도
    </BaseButton>
  </div>
</template>
