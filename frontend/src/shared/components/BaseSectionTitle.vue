<script setup lang="ts">
withDefaults(
  defineProps<{
    title: string
    description?: string
    level?: 2 | 3
  }>(),
  { level: 2 },
)
</script>

<template>
  <div class="flex flex-wrap items-end justify-between gap-x-5 gap-y-1">
    <div>
      <component
        :is="`h${level}`"
        class="relative pl-4 text-18 font-extrabold tracking-tighter text-ink desktop:text-20"
      >
        <span
          aria-hidden="true"
          class="absolute top-1 left-0 size-2.5 border-t-2 border-l-2 border-focus"
        />{{ title }}
      </component>
      <p v-if="description" class="mt-1 pl-4 text-14 text-ink-sub">{{ description }}</p>
    </div>
    <div v-if="$slots.aside" class="text-12 text-ink-mute"><slot name="aside" /></div>
  </div>
</template>
