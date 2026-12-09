<script setup lang="ts">
import { computed, ref } from 'vue'

import { HOME_INDEX_LABEL, NO_REPRESENTATIVE, homeIndexClassTag } from '../homeIndex'
import { PH, PW } from '../scenes/sceneKit'
import type { HomeEtfIndexItem } from '../types'
import EtfIndexScene from './EtfIndexScene.vue'

// 캐러셀 카드 한 장. 옆 카드는 번호만 보이는 회색 카드이고, 앞으로 오면 네이비로 바뀌며 내용이 나타난다 (시안)
const props = defineProps<{
  item: HomeEtfIndexItem
  /** 01부터 세는 카드 번호 */
  no: string
  position: 'current' | 'prev' | 'next' | 'hidden'
}>()

const isCurrent = computed(() => props.position === 'current')
const label = computed(() => HOME_INDEX_LABEL[props.item.homeIndex])
const classTag = computed(() => homeIndexClassTag(props.item))

// 커서 위치를 그림 좌표로 바꿔 그림에 넘긴다 (터치는 넘기지 않는다)
const gfx = ref<HTMLElement>()
const pointer = ref<{ x: number; y: number } | null>(null)
function onPointerMove(event: PointerEvent) {
  const box = gfx.value?.getBoundingClientRect()
  if (!box || event.pointerType === 'touch' || box.width === 0) return
  pointer.value = {
    x: ((event.clientX - box.left) / box.width) * PW,
    y: ((event.clientY - box.top) / box.height) * PH,
  }
}
</script>

<template>
  <article
    class="relative size-full rounded-2xl bg-linear-to-b from-line-strong to-ink-faint/70 transition-colors duration-200 group-hover:from-brand-soft motion-reduce:transition-none group-hover:to-brand-line"
    @pointermove="onPointerMove"
    @pointerleave="pointer = null"
  >
    <!-- 앞 카드의 네이비 바탕은 겹쳐 두고 투명도로 바꾼다 -->
    <div
      aria-hidden="true"
      :class="[
        'absolute inset-0 rounded-2xl bg-linear-to-b from-card to-card-deep transition-opacity duration-400 ease-soft motion-reduce:transition-none',
        isCurrent ? 'opacity-100' : 'opacity-0',
      ]"
    />
    <span
      aria-hidden="true"
      :class="[
        'absolute top-4 font-mono text-16 font-medium text-white/85 transition-opacity duration-200 motion-reduce:transition-none',
        position === 'prev' ? 'left-5' : 'right-5',
        position === 'prev' || position === 'next' ? 'opacity-100' : 'opacity-0',
      ]"
    >
      {{ no }}
    </span>
    <!-- 옆 카드에 커서를 올리면 넘길 방향을 보여 준다 -->
    <span
      v-if="position === 'prev' || position === 'next'"
      aria-hidden="true"
      :class="[
        'absolute top-1/2 flex size-12 -translate-y-1/2 items-center justify-center rounded-full bg-white/25 text-30 font-bold text-white opacity-0 transition-opacity duration-200 group-hover:opacity-100 group-focus-visible:opacity-100 motion-reduce:transition-none',
        position === 'prev' ? 'left-6' : 'right-6',
      ]"
    >
      {{ position === 'prev' ? '‹' : '›' }}
    </span>
    <div
      aria-hidden="true"
      :class="[
        'absolute -top-7 left-9 flex h-9 items-start gap-2 rounded-t-xl bg-card px-4 pt-2 font-mono text-16 font-medium text-white transition-opacity duration-200 motion-reduce:transition-none',
        isCurrent ? 'opacity-100 delay-200' : 'opacity-0',
      ]"
    >
      <span class="mt-1.5 size-2 rounded-full bg-focus" />{{ no }}
    </div>

    <div
      :class="[
        'absolute inset-0 flex flex-col p-8 text-white transition-opacity motion-reduce:transition-none',
        isCurrent
          ? 'opacity-100 delay-200 duration-400'
          : 'pointer-events-none opacity-0 duration-200',
      ]"
    >
      <div class="flex items-center justify-between text-18 text-white/90">
        <span>{{ item.ticker === null ? '' : classTag.text }}</span>
        <span class="font-mono">{{ item.ticker }}</span>
      </div>
      <div ref="gfx" class="mx-auto mt-10 h-64 w-84">
        <EtfIndexScene v-if="isCurrent" :home-index="item.homeIndex" :pointer="pointer" />
      </div>
      <h3 class="mt-auto text-30 font-bold tracking-tight">{{ label.name }}</h3>
      <div class="mt-2 flex items-end justify-between gap-3">
        <p class="text-16 text-white/85">
          {{ item.ticker === null ? NO_REPRESENTATIVE : label.description }}
        </p>
        <!-- 링크를 카드 전체로 넓혀 메인 카드 어디를 눌러도 상세로 간다 (MVP-H02 보충) -->
        <RouterLink
          v-if="isCurrent && item.ticker !== null"
          :to="`/etf/${encodeURIComponent(item.ticker)}`"
          draggable="false"
          class="shrink-0 rounded-md px-1.5 py-1 text-16 font-bold whitespace-nowrap text-white after:absolute after:inset-0 after:rounded-2xl hover:bg-white/10 focus-visible:outline-2 focus-visible:outline-offset-3 focus-visible:outline-focus"
        >
          상세 보기 ›
        </RouterLink>
      </div>
    </div>
  </article>
</template>
