<script setup lang="ts">
withDefaults(
  defineProps<{
    /** text: 글자 줄, block: 카드·그래프 자리, circle: 아바타 자리 */
    shape?: 'text' | 'block' | 'circle'
    /** text일 때 줄 수 */
    lines?: number
  }>(),
  { shape: 'text', lines: 1 },
)

// block·circle 크기는 부모가 class로 정한다 (예: class="h-20"). 주석을 template에 두면 루트가 둘이 되어 class가 안 넘어간다
const BONE = 'animate-pulse bg-sunken motion-reduce:animate-none'
</script>

<template>
  <div v-if="shape === 'text'" aria-hidden="true" class="grid gap-2">
    <div
      v-for="n in lines"
      :key="n"
      data-bone
      :class="[BONE, 'h-3.5 rounded-sm', n === lines && lines > 1 ? 'w-3/5' : 'w-full']"
    />
  </div>
  <div
    v-else-if="shape === 'circle'"
    aria-hidden="true"
    data-bone
    :class="[BONE, 'size-10 rounded-full']"
  />
  <div v-else aria-hidden="true" data-bone :class="[BONE, 'min-h-8 w-full rounded-xl']" />
</template>
