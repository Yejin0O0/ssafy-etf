<script setup lang="ts">
import { useToast } from '@/shared/composables/useToast'

const { toasts, runAction, pause, resume } = useToast()

// 마우스와 포커스 중 하나라도 토스트 위에 있으면 멈춘다
const holds = new Map<number, Set<'hover' | 'focus'>>()

function hold(id: number, why: 'hover' | 'focus') {
  const set = holds.get(id) ?? new Set()
  if (set.size === 0) pause(id)
  set.add(why)
  holds.set(id, set)
}

function release(id: number, why: 'hover' | 'focus') {
  const set = holds.get(id)
  if (!set?.delete(why) || set.size > 0) return
  holds.delete(id)
  resume(id)
}
</script>

<template>
  <div
    role="status"
    aria-live="polite"
    class="pointer-events-none fixed inset-x-0 bottom-6 z-50 flex flex-col items-center gap-2 px-4"
  >
    <TransitionGroup
      enter-from-class="opacity-0 translate-y-2 motion-reduce:translate-y-0"
      leave-to-class="opacity-0"
      enter-active-class="transition duration-250 ease-soft motion-reduce:transition-none"
      leave-active-class="transition duration-200 ease-soft motion-reduce:transition-none"
    >
      <div
        v-for="t in toasts"
        :key="t.id"
        data-toast
        @mouseenter="hold(t.id, 'hover')"
        @mouseleave="release(t.id, 'hover')"
        @focusin="hold(t.id, 'focus')"
        @focusout="release(t.id, 'focus')"
        class="pointer-events-auto flex max-w-lg items-center gap-3 rounded-lg bg-ink px-5 py-3.5 text-15 text-white shadow-pop"
      >
        <span>{{ t.message }}</span>
        <button
          v-if="t.action"
          type="button"
          class="rounded-full bg-white px-3 py-1 text-13 font-extrabold text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
          @click="runAction(t.id)"
        >
          {{ t.action.label }}
        </button>
      </div>
    </TransitionGroup>
  </div>
</template>
