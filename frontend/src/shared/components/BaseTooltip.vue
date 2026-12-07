<script setup lang="ts">
import { ref, useId } from 'vue'

defineProps<{ text: string }>()

const id = useId()
// Esc로 닫은 뒤에는 마우스를 다시 올리거나 포커스를 다시 줄 때까지 숨긴다 (WCAG 1.4.13)
const isDismissed = ref(false)
</script>

<template>
  <span
    class="group relative inline-flex"
    @mouseenter="isDismissed = false"
    @focusin="isDismissed = false"
  >
    <span
      tabindex="0"
      :aria-describedby="id"
      class="cursor-help rounded-sm underline decoration-line-strong decoration-dotted underline-offset-4 focus-visible:outline-2 focus-visible:outline-focus"
      @keydown.esc="isDismissed = true"
      ><slot
    /></span>
    <span
      :id="id"
      role="tooltip"
      :class="[
        'pointer-events-none absolute bottom-full left-1/2 z-10 mb-1.5 w-max max-w-60 -translate-x-1/2 rounded-md bg-ink px-2.5 py-1.5 text-12 font-semibold text-white opacity-0 transition duration-200 ease-soft',
        !isDismissed && 'group-hover:opacity-100 group-focus-within:opacity-100',
      ]"
      >{{ text }}</span
    >
  </span>
</template>
