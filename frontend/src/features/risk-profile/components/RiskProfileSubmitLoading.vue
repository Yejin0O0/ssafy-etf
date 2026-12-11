<script setup lang="ts">
import { onBeforeUnmount, ref, watch } from 'vue'
import peekLine from '@/assets/characters/peek-line.webp'
import { AXIS_LABELS } from '../axisLabels'
import type { RiskProfileResult } from '../types'

// 제출 로딩 (목업 qload). 결과를 받으면 세 기준의 판정을 한 줄씩 보여 준 뒤 done을 알린다.
// 판정은 서버 응답 값을 그대로 쓴다
const props = defineProps<{ result: RiskProfileResult | null }>()
const emit = defineEmits<{ done: [] }>()

const FIRST_LINE_MS = 250
const NEXT_LINE_MS = 380
const HOLD_MS = 700

const lines = ref<{ name: string; side: string }[]>([])
const timers: ReturnType<typeof setTimeout>[] = []
const later = (ms: number, run: () => void) => timers.push(setTimeout(run, ms))

function reveal(result: RiskProfileResult) {
  const all = result.axes.map((a) => ({
    // 모르는 기준이 와도 로딩이 멈추지 않게 서버 값을 그대로 보여 준다
    name: AXIS_LABELS[a.axis]?.name ?? a.axis,
    side: AXIS_LABELS[a.axis]?.sides[a.side] ?? a.side,
  }))
  all.forEach((line, i) => later(FIRST_LINE_MS + i * NEXT_LINE_MS, () => lines.value.push(line)))
  later(FIRST_LINE_MS + (all.length - 1) * NEXT_LINE_MS + HOLD_MS, () => emit('done'))
}

watch(
  () => props.result,
  (result) => {
    if (result && lines.value.length === 0 && timers.length === 0) reveal(result)
  },
  { immediate: true },
)
onBeforeUnmount(() => timers.forEach(clearTimeout))
</script>

<template>
  <section
    data-testid="submit-loading"
    aria-live="polite"
    class="fixed inset-0 z-10 grid place-items-center bg-sunken"
  >
    <div class="relative w-80">
      <img
        :src="peekLine"
        alt=""
        aria-hidden="true"
        class="absolute bottom-full left-0 h-auto w-24"
      />
      <p class="mb-2 text-24 font-bold tracking-tight text-ink">답을 정리하고 있어요</p>
      <TransitionGroup
        tag="ul"
        enter-from-class="translate-y-1.5 opacity-0"
        enter-active-class="transition duration-400 ease-soft motion-reduce:transition-none"
      >
        <li
          v-for="line in lines"
          :key="line.name"
          class="flex justify-between gap-5 border-t border-line py-3 text-16 text-ink-body"
        >
          <span>{{ line.name }}</span
          ><b class="text-ink">{{ line.side }}</b>
        </li>
      </TransitionGroup>
    </div>
  </section>
</template>
