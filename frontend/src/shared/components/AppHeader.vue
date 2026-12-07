<script setup lang="ts">
withDefaults(
  defineProps<{
    nav: { to: string; label: string }[]
    brand?: string
  }>(),
  { brand: 'ETF 시작 가이드' },
)
</script>

<template>
  <header class="border-b border-line-soft bg-surface">
    <div
      class="mx-auto flex max-w-6xl flex-wrap items-center gap-x-6 gap-y-3 px-4 py-3 desktop:flex-nowrap desktop:px-12"
    >
      <RouterLink
        to="/"
        class="flex-none rounded-sm text-18 font-extrabold tracking-tighter text-ink focus-visible:outline-2 focus-visible:outline-focus"
      >
        {{ brand }}
      </RouterLink>

      <div v-if="$slots.search" class="order-3 w-full desktop:order-none desktop:max-w-sm">
        <slot name="search" />
      </div>

      <nav
        aria-label="주 메뉴"
        class="order-4 w-full overflow-x-auto desktop:order-none desktop:ml-auto desktop:w-auto"
      >
        <ul class="flex gap-5 desktop:gap-6">
          <li v-for="item in nav" :key="item.to">
            <RouterLink
              :to="item.to"
              class="text-14 font-semibold whitespace-nowrap text-ink-label hover:text-brand desktop:text-15"
              active-class="text-ink! font-extrabold"
            >
              {{ item.label }}
            </RouterLink>
          </li>
        </ul>
      </nav>

      <div class="ml-auto flex flex-none items-center gap-2 desktop:ml-0">
        <slot name="account" />
      </div>
    </div>
  </header>
</template>
