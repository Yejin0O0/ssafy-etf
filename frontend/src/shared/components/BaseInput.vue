<script setup lang="ts">
import { useId } from 'vue'

defineOptions({ inheritAttrs: false })

defineProps<{
  label: string
  error?: string
  hint?: string
}>()

const model = defineModel<string>({ required: true })
const id = useId()
</script>

<template>
  <div class="grid gap-1.5">
    <label :for="id" class="text-13 font-bold text-ink-label">{{ label }}</label>
    <input
      :id="id"
      v-model="model"
      v-bind="$attrs"
      :aria-invalid="error ? true : undefined"
      :aria-describedby="error ? `${id}-error` : hint ? `${id}-hint` : undefined"
      :class="[
        'h-12 rounded-lg border-2 px-4 text-15 text-ink outline-none transition duration-200 ease-soft placeholder:text-ink-faint',
        error
          ? 'border-caution bg-caution-soft'
          : 'border-transparent bg-sunken focus:border-focus focus:bg-surface',
      ]"
    />
    <p v-if="error" :id="`${id}-error`" data-error class="text-13 font-semibold text-caution">
      {{ error }}
    </p>
    <p v-else-if="hint" :id="`${id}-hint`" class="text-13 text-ink-mute">{{ hint }}</p>
  </div>
</template>
