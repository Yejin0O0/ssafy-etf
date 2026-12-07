<script setup lang="ts">
import peekLine from '@/assets/characters/peek-line.webp'

defineProps<{
  title: string
  description?: string
}>()
</script>

<template>
  <div
    class="grid justify-items-center gap-1.5 rounded-xl border border-line bg-surface px-5 py-8 text-center"
  >
    <img :src="peekLine" alt="" aria-hidden="true" class="w-24" />
    <b class="text-16 font-extrabold tracking-tight text-ink">{{ title }}</b>
    <p v-if="description" class="text-14 text-ink-sub">{{ description }}</p>
    <div v-if="$slots.action" class="mt-2.5">
      <slot name="action" />
    </div>
  </div>
</template>
