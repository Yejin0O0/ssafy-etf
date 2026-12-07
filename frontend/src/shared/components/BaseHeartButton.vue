<script setup lang="ts">
const props = withDefaults(
  defineProps<{
    /** 찜한 상태 */
    isPressed: boolean
    disabled?: boolean
  }>(),
  { disabled: false },
)

const emit = defineEmits<{ toggle: [next: boolean] }>()
</script>

<template>
  <button
    type="button"
    aria-label="관심 ETF 찜"
    :aria-pressed="isPressed"
    :disabled="disabled"
    class="grid size-10 flex-none place-items-center rounded-full border border-line bg-surface transition duration-200 ease-soft hover:border-brand-line focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus active:scale-90 motion-reduce:active:scale-100 disabled:cursor-not-allowed disabled:opacity-35"
    @click="emit('toggle', !props.isPressed)"
  >
    <svg viewBox="0 0 24 24" aria-hidden="true" class="size-5">
      <path
        d="M12 20.3 4.6 13a4.6 4.6 0 0 1 6.5-6.6l.9.9.9-.9a4.6 4.6 0 0 1 6.5 6.6Z"
        stroke-width="1.8"
        stroke-linejoin="round"
        :class="[
          'transition duration-200 ease-soft',
          isPressed ? 'fill-like stroke-like' : 'fill-none stroke-ink',
        ]"
      />
    </svg>
  </button>
</template>
