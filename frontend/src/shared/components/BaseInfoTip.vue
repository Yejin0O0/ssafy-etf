<script setup lang="ts">
import { ref, useId } from 'vue'

withDefaults(
  defineProps<{
    /** 무엇에 대한 설명인지. 버튼 이름이 "<label> 설명"이 된다 */
    label: string
    text: string
    /** 설명 위치. center: 버튼 가운데, end: 버튼 오른쪽 끝에 맞춘다(오른쪽 끝에 놓인 버튼이 화면 밖으로 넘치지 않게) */
    align?: 'center' | 'end'
  }>(),
  { align: 'center' },
)

const ALIGN = { center: 'left-1/2 -translate-x-1/2', end: 'right-0' } as const

const id = useId()
const isPinned = ref(false)
</script>

<template>
  <span class="group relative inline-flex align-middle">
    <button
      type="button"
      :aria-label="`${label} 설명`"
      :aria-describedby="id"
      :aria-expanded="isPinned"
      class="grid size-4.5 place-items-center rounded-full border border-ink-mute font-mono text-12 leading-none font-bold text-ink-mute hover:border-ink hover:text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
      @click="isPinned = !isPinned"
      @blur="isPinned = false"
      @keydown.esc="isPinned = false"
    >
      i
    </button>
    <span
      :id="id"
      role="tooltip"
      :class="[
        ALIGN[align],
        'pointer-events-none absolute bottom-full z-10 mb-2 w-60 rounded-md bg-ink px-3 py-2 text-12 leading-relaxed font-medium text-white transition duration-200 ease-soft',
        isPinned
          ? 'opacity-100'
          : 'opacity-0 group-hover:opacity-100 group-focus-within:opacity-100',
      ]"
      >{{ text }}</span
    >
  </span>
</template>
