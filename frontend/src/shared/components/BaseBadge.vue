<script setup lang="ts">
type Tone = 'caution' | 'neutral' | 'brand'

withDefaults(defineProps<{ tone?: Tone }>(), { tone: 'caution' })

const TONE: Record<Tone, string> = {
  caution: 'bg-caution-soft text-caution',
  neutral: 'bg-sunken text-ink-label',
  brand: 'bg-brand-soft text-brand',
}
</script>

<template>
  <span
    :class="[
      'inline-flex items-center rounded-sm px-2 py-0.5 text-12 font-extrabold whitespace-nowrap',
      TONE[tone],
    ]"
    ><slot
  /></span>
</template>
