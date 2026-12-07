<script setup lang="ts" generic="T extends string">
import { ref } from 'vue'

const props = defineProps<{
  items: { value: T; label: string }[]
  /** 탭 묶음의 이름 (화면 읽기 프로그램용) */
  label: string
  /**
   * 넘기면 탭 id를 `<idPrefix>-tab-<value>`, aria-controls를 `<idPrefix>-panel-<value>`로 단다.
   * 패널에는 같은 규칙으로 id와 role="tabpanel", aria-labelledby를 붙인다.
   */
  idPrefix?: string
}>()

const model = defineModel<T>({ required: true })
const list = ref<HTMLElement>()

function select(index: number) {
  const value = props.items[index]!.value
  model.value = value
  // v-for의 ref 배열은 순서가 보장되지 않아 값으로 찾는다
  list.value?.querySelector<HTMLElement>(`[data-value="${value}"]`)?.focus()
}

function onKeydown(e: KeyboardEvent, i: number) {
  const n = props.items.length
  const next = {
    ArrowRight: (i + 1) % n,
    ArrowLeft: (i - 1 + n) % n,
    Home: 0,
    End: n - 1,
  }[e.key]
  if (next === undefined) return
  e.preventDefault()
  select(next)
}
</script>

<template>
  <div ref="list" role="tablist" :aria-label="label" class="flex gap-1 overflow-x-auto">
    <button
      v-for="(item, i) in items"
      :id="idPrefix ? `${idPrefix}-tab-${item.value}` : undefined"
      :key="item.value"
      type="button"
      role="tab"
      :data-value="item.value"
      :aria-selected="item.value === model"
      :aria-controls="idPrefix ? `${idPrefix}-panel-${item.value}` : undefined"
      :tabindex="item.value === model ? 0 : -1"
      :class="[
        'h-9 flex-none rounded-full px-3.5 text-14 font-bold transition duration-200 ease-soft focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus',
        item.value === model ? 'bg-ink text-white' : 'text-ink-mute hover:text-ink',
      ]"
      @click="model = item.value"
      @keydown="onKeydown($event, i)"
    >
      {{ item.label }}
    </button>
  </div>
</template>
