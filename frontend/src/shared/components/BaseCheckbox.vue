<script setup lang="ts">
import { useId } from 'vue'

withDefaults(
  defineProps<{
    required?: boolean
    description?: string
    disabled?: boolean
  }>(),
  { required: false, disabled: false },
)

const model = defineModel<boolean>({ required: true })
const id = useId()
</script>

<template>
  <div class="grid gap-1">
    <label
      :class="[
        'inline-flex items-center gap-2.5 text-15 text-ink',
        disabled ? 'cursor-not-allowed opacity-35' : 'cursor-pointer',
      ]"
    >
      <input
        v-model="model"
        type="checkbox"
        :required="required"
        :disabled="disabled"
        :aria-describedby="description ? `${id}-desc` : undefined"
        class="size-5 flex-none accent-brand focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
      />
      <span
        ><slot /><em v-if="required" class="ml-1 text-13 font-bold text-brand not-italic"
          >(필수)</em
        ></span
      >
    </label>
    <p v-if="description" :id="`${id}-desc`" class="pl-7.5 text-13 text-ink-mute">
      {{ description }}
    </p>
  </div>
</template>
