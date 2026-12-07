<script lang="ts">
// 창이 여러 개 열려도 마지막 창이 닫힐 때만 스크롤 잠금을 푼다
let lockCount = 0
</script>

<script setup lang="ts">
import { nextTick, onBeforeUnmount, ref, useId, watch } from 'vue'

defineProps<{
  title: string
  description?: string
}>()

const isOpen = defineModel<boolean>('isOpen', { required: true })
const id = useId()
const panel = ref<HTMLElement>()
let opener: HTMLElement | null = null
let hasLock = false

function lockScroll() {
  if (hasLock) return
  hasLock = true
  if (lockCount++ === 0) document.body.style.overflow = 'hidden'
}

function unlockScroll() {
  if (!hasLock) return
  hasLock = false
  if (--lockCount === 0) document.body.style.overflow = ''
}

const FOCUSABLE =
  'button:not([disabled]), a[href], input:not([disabled]), textarea, select, [tabindex]:not([tabindex="-1"])'
const focusables = () => [...(panel.value?.querySelectorAll<HTMLElement>(FOCUSABLE) ?? [])]

function close() {
  isOpen.value = false
}

function onKeydown(e: KeyboardEvent) {
  if (e.key === 'Escape') {
    e.preventDefault()
    close()
    return
  }
  if (e.key !== 'Tab') return
  const list = focusables()
  if (!list.length) return
  const first = list[0]!
  const last = list[list.length - 1]!
  const current = document.activeElement as HTMLElement | null
  // 창 자체(글자를 눌렀을 때)나 목록 밖에 포커스가 있어도 창 안으로 돌려보낸다
  const isInside = current !== null && list.includes(current)
  if (!e.shiftKey && (current === last || !isInside)) {
    e.preventDefault()
    first.focus()
  } else if (e.shiftKey && (current === first || !isInside)) {
    e.preventDefault()
    last.focus()
  }
}

watch(
  isOpen,
  async (v) => {
    if (v) {
      opener = document.activeElement as HTMLElement | null
      lockScroll()
      await nextTick()
      ;(focusables()[0] ?? panel.value)?.focus()
    } else if (hasLock) {
      unlockScroll()
      opener?.focus()
      opener = null
    }
  },
  { immediate: true },
)

onBeforeUnmount(unlockScroll)
</script>

<template>
  <Teleport to="body">
    <div v-if="isOpen" class="fixed inset-0 z-50 grid place-items-center p-4">
      <div data-scrim class="absolute inset-0 bg-ink/40" @click="close" />
      <div
        ref="panel"
        role="dialog"
        aria-modal="true"
        :aria-labelledby="`${id}-title`"
        :aria-describedby="description ? `${id}-desc` : undefined"
        tabindex="-1"
        class="relative w-full max-w-sm rounded-2xl bg-surface p-6 shadow-hero focus:outline-none"
        @keydown="onKeydown"
      >
        <h2 :id="`${id}-title`" class="text-20 font-extrabold tracking-tighter text-ink">
          {{ title }}
        </h2>
        <p v-if="description" :id="`${id}-desc`" class="mt-2 text-15 text-ink-body">
          {{ description }}
        </p>
        <slot />
        <div v-if="$slots.actions" class="mt-6 flex justify-end gap-2">
          <slot name="actions" />
        </div>
      </div>
    </div>
  </Teleport>
</template>
