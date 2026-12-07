<script setup lang="ts">
import { nextTick, onBeforeUnmount, ref, useId, watch } from 'vue'

defineProps<{
  nickname: string
  /** 로그아웃 위에 놓을 메뉴. 예: [{ label: '내 정보', to: '/me' }] */
  items: { label: string; to: string }[]
}>()

const emit = defineEmits<{ logout: [] }>()

const id = useId()
const isOpen = ref(false)
const root = ref<HTMLElement>()
const trigger = ref<HTMLButtonElement>()

const menuItems = () => [...(root.value?.querySelectorAll<HTMLElement>('[role="menuitem"]') ?? [])]

async function openMenu(focusFirst: boolean) {
  isOpen.value = true
  await nextTick()
  if (focusFirst) menuItems()[0]?.focus()
}

function close(returnFocus = false) {
  isOpen.value = false
  if (returnFocus) trigger.value?.focus()
}

function move(step: number) {
  const list = menuItems()
  const i = list.indexOf(document.activeElement as HTMLElement)
  list[(i + step + list.length) % list.length]?.focus()
}

function onMenuKeydown(e: KeyboardEvent) {
  if (e.key === 'ArrowDown') move(1)
  else if (e.key === 'ArrowUp') move(-1)
  else if (e.key === 'Escape') close(true)
  else return
  e.preventDefault()
}

function logout() {
  close()
  emit('logout')
}

function onOutside(e: PointerEvent) {
  if (!root.value?.contains(e.target as Node)) close()
}

watch(isOpen, (v) =>
  v
    ? document.addEventListener('pointerdown', onOutside)
    : document.removeEventListener('pointerdown', onOutside),
)
onBeforeUnmount(() => document.removeEventListener('pointerdown', onOutside))
</script>

<template>
  <div
    ref="root"
    class="relative"
    @focusout="(e) => !root?.contains(e.relatedTarget as Node) && close()"
  >
    <button
      ref="trigger"
      type="button"
      aria-haspopup="menu"
      :aria-expanded="isOpen"
      :aria-controls="`${id}-menu`"
      class="inline-flex h-9 items-center gap-1.5 rounded-full border border-line bg-surface pr-3 pl-4 text-14 font-bold text-ink transition duration-200 ease-soft hover:border-brand-line focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
      @click="isOpen ? close() : openMenu(false)"
      @keydown.down.prevent="openMenu(true)"
      @keydown.esc="close()"
    >
      <span class="max-w-32 truncate">{{ nickname }}</span>
      <svg aria-hidden="true" viewBox="0 0 20 20" class="size-4 text-ink-mute">
        <path
          d="m5 8 5 5 5-5"
          fill="none"
          stroke="currentColor"
          stroke-width="1.8"
          stroke-linecap="round"
        />
      </svg>
    </button>

    <ul
      v-if="isOpen"
      :id="`${id}-menu`"
      role="menu"
      :aria-label="`${nickname} 메뉴`"
      class="absolute top-full right-0 z-30 mt-2 min-w-44 rounded-xl border border-line bg-surface p-1.5 shadow-pop"
      @keydown="onMenuKeydown"
    >
      <li v-for="item in items" :key="item.to" role="none">
        <RouterLink
          :to="item.to"
          role="menuitem"
          tabindex="-1"
          class="flex w-full rounded-md px-3 py-2.5 text-14 font-semibold text-ink hover:bg-page focus-visible:bg-brand-soft focus-visible:outline-none"
          @click="close()"
        >
          {{ item.label }}
        </RouterLink>
      </li>
      <li role="none" class="mt-1 border-t border-line-soft pt-1">
        <button
          type="button"
          role="menuitem"
          tabindex="-1"
          class="flex w-full rounded-md px-3 py-2.5 text-left text-14 font-semibold text-ink-sub hover:bg-page focus-visible:bg-brand-soft focus-visible:outline-none"
          @click="logout"
        >
          로그아웃
        </button>
      </li>
    </ul>
  </div>
</template>
