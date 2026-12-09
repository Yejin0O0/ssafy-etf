<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'

import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'

import { HOME_INDEX_LABEL } from '../homeIndex'
import type { HomeEtfIndexItem } from '../types'
import EtfIndexCard from './EtfIndexCard.vue'

const props = defineProps<{
  items: HomeEtfIndexItem[] | undefined
  isPending: boolean
  isError: boolean
}>()
defineEmits<{ retry: [] }>()

/** 지금 가운데 있는 카드. 화면 상태라서 주소에 남기지 않는다 (MVP-H02) */
const index = defineModel<number>('index', { default: 0 })

/** 이 거리보다 길게 끌거나 밀면 넘긴다 (MVP-H02 보충) */
const SWIPE_THRESHOLD = 50
/** 시안의 무대 크기(px). 자리가 좁으면 통째로 줄인다 */
const STAGE_W = 585
const STAGE_H = 609

const count = computed(() => props.items?.length ?? 0)
const pad = (n: number) => String(n).padStart(2, '0')
const counter = computed(() => `${pad(index.value + 1)} / ${pad(count.value)}`)
const currentName = computed(() => {
  const item = props.items?.[index.value]
  return item ? HOME_INDEX_LABEL[item.homeIndex].name : ''
})
const announcement = ref('')

function go(next: number) {
  if (count.value === 0) return
  const n = ((next % count.value) + count.value) % count.value
  if (n === index.value) return
  index.value = n
  const item = props.items![n]!
  announcement.value = `${pad(n + 1)} / ${pad(count.value)} ${HOME_INDEX_LABEL[item.homeIndex].name}`
}
const move = (step: number) => go(index.value + step)

// 원통에 꽂힌 카드 덱: 정면 기준 상대 위치(d)마다 자리를 정한다. 시안보다 옆 카드를 바깥으로 더 빼서 누를 곳을 넓혔다
type Slot = { x: number; y: number; z: number; ry: number; rz: number; s: number; o: number }
const SLOT: Record<number, Slot> = {
  0: { x: 0, y: 0, z: 0, ry: 0, rz: 0, s: 1, o: 1 },
  [-1]: { x: -150, y: 24, z: -110, ry: -16, rz: -3.2, s: 0.86, o: 1 },
  1: { x: 150, y: 24, z: -110, ry: 16, rz: 3.2, s: 0.86, o: 1 },
  [-2]: { x: -180, y: 30, z: -330, ry: -38, rz: -5, s: 0.8, o: 0 },
  2: { x: 180, y: 30, z: -330, ry: 38, rz: 5, s: 0.8, o: 0 },
  [-3]: { x: 0, y: 34, z: -520, ry: 0, rz: 0, s: 0.76, o: 0 },
}
function rel(i: number, c = index.value) {
  const n = count.value
  let d = (((i - c) % n) + n) % n
  if (d > Math.floor((n - 1) / 2)) d -= n
  return d
}
type Position = 'current' | 'prev' | 'next' | 'hidden'
const positionOf = (i: number): Position => {
  const d = rel(i)
  return d === 0 ? 'current' : d === -1 ? 'prev' : d === 1 ? 'next' : 'hidden'
}

// 옆 카드에 커서를 올리면 바깥으로 살짝 빠져나온다
const hovered = ref<number | null>(null)
// 뒤쪽을 돌아 반대편으로 건너가는 카드는 덱을 가로지르지 않게 움직임 없이 옮긴다
const jumping = ref(new Set<number>())
// 같은 날 다시 받은 세트가 짧아지면 범위 안으로 돌린다
watch(count, (n) => {
  if (n > 0 && index.value >= n) index.value = 0
})

watch(index, (cur, old) => {
  const set = new Set<number>()
  for (let i = 0; i < count.value; i++) {
    const before = rel(i, old)
    const after = rel(i, cur)
    if (Math.abs(before - after) > 1) set.add(i)
  }
  jumping.value = set
  requestAnimationFrame(() => requestAnimationFrame(() => (jumping.value = new Set())))
})

function cardStyle(i: number) {
  const d = rel(i)
  const p = SLOT[d] ?? SLOT[-3]!
  const peek = hovered.value === i && Math.abs(d) === 1 ? (d < 0 ? -24 : 24) : 0
  return {
    transform: `translate3d(${p.x + peek}px, ${p.y}px, ${p.z}px) rotateY(${p.ry}deg) rotateZ(${p.rz}deg) scale(${p.s})`,
    opacity: p.o,
    zIndex: 10 - Math.abs(d) * 2 + (d === 0 ? 5 : 0),
  }
}

// 옆 카드만 Enter·Space로 앞으로 가져온다. 메인 카드의 키는 안쪽 상세 링크가 받도록 그대로 둔다
function onCardKey(event: KeyboardEvent, i: number) {
  if (positionOf(i) === 'current') return
  event.preventDefault()
  onCardClick(i)
}

function onCardClick(i: number) {
  const position = positionOf(i)
  if (position === 'prev' || position === 'next') go(i)
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'ArrowLeft') move(-1)
  else if (event.key === 'ArrowRight') move(1)
  else return
  event.preventDefault()
  // 상세 링크에 있던 포커스는 카드가 바뀌며 사라진다. 계속 넘길 수 있게 캐러셀로 옮긴다
  if (event.target !== frame.value) frame.value?.focus()
}

// 끌기·밀기. 넘긴 직후 따라오는 클릭은 상세 이동·여백 넘김으로 쓰지 않는다
// 끌기는 처음 누른 포인터 하나로만 판단하고, 무대 밖에서 놓아도 끝낸다
let drag: { x: number; id: number } | null = null
let swiped = false
function onPointerDown(event: PointerEvent) {
  if (drag) return
  drag = { x: event.clientX, id: event.pointerId }
  swiped = false
  window.addEventListener('pointerup', onPointerUp)
  window.addEventListener('pointercancel', onPointerCancel)
}
function endDrag() {
  drag = null
  window.removeEventListener('pointerup', onPointerUp)
  window.removeEventListener('pointercancel', onPointerCancel)
}
function onPointerCancel(event: PointerEvent) {
  if (drag && event.pointerId === drag.id) endDrag()
}
function onPointerUp(event: PointerEvent) {
  if (!drag || event.pointerId !== drag.id) return
  const dx = event.clientX - drag.x
  endDrag()
  if (Math.abs(dx) < SWIPE_THRESHOLD) return
  swiped = true
  // 터치로 민 뒤에는 클릭이 안 올 수 있다. 오지 않으면 다음 클릭을 막지 않게 곧 푼다
  setTimeout(() => (swiped = false), 350)
  move(dx < 0 ? 1 : -1)
}
function onClickCapture(event: MouseEvent) {
  if (!swiped) return
  swiped = false
  event.preventDefault()
  event.stopPropagation()
}

// 무대 크기를 자리 폭에 맞춰 줄인다. 데스크탑은 히어로 옆에 서서 첫 화면에 다 보이도록 화면 높이에도 맞춘다.
// 모바일은 히어로 아래에 쌓이니 높이는 보지 않는다 (#84)
const DESKTOP_QUERY = '(min-width: 56.3125rem)' // theme.css --breakpoint-desktop
const frame = ref<HTMLElement>()
const k = ref(1)
let observer: ResizeObserver | undefined
function fit() {
  const width = frame.value?.clientWidth ?? STAGE_W
  // 아직 자리가 잡히지 않아 폭이 0이면 무대가 접히지 않게 이번 계산은 건너뛴다
  if (width === 0) return
  const byWidth = width / STAGE_W
  const desktop = typeof matchMedia !== 'function' || matchMedia(DESKTOP_QUERY).matches
  const byHeight = desktop ? Math.max(0.5, (window.innerHeight - 200) / STAGE_H) : 1
  k.value = Math.min(1, byWidth, byHeight)
}
onMounted(() => {
  fit()
  if (typeof ResizeObserver === 'function' && frame.value) {
    observer = new ResizeObserver(fit)
    observer.observe(frame.value)
  }
  window.addEventListener('resize', fit)
})
onBeforeUnmount(() => {
  endDrag()
  observer?.disconnect()
  window.removeEventListener('resize', fit)
})
</script>

<template>
  <section
    ref="frame"
    data-testid="home-carousel"
    aria-label="오늘의 ETF INDEX"
    aria-roledescription="캐러셀"
    :aria-busy="isPending ? 'true' : undefined"
    :tabindex="items ? 0 : undefined"
    class="flex w-full flex-col items-center rounded-2xl focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-focus"
    @keydown="onKeydown"
  >
    <BaseSkeleton v-if="isPending" shape="block" class="h-96 w-72 rounded-2xl" />
    <BaseErrorState
      v-else-if="isError || !items"
      title="오늘의 ETF를 불러오지 못했어요"
      @retry="$emit('retry')"
    />
    <template v-else>
      <p
        data-testid="carousel-badge"
        aria-hidden="true"
        class="inline-flex h-9 items-center gap-2 rounded-full border border-line-strong bg-surface/45 px-4 text-14 font-medium tracking-tight whitespace-nowrap text-ink desktop:h-12 desktop:gap-3 desktop:px-6 desktop:text-18"
      >
        <span class="size-2 rounded-full bg-focus desktop:size-2.5" />선택됨 · {{ currentName }}
      </p>

      <div
        class="mt-5 desktop:mt-8"
        :style="{ width: `${STAGE_W * k}px`, height: `${STAGE_H * k}px` }"
      >
        <div
          data-testid="carousel-stage"
          class="relative origin-top-left touch-pan-y select-none"
          :style="{ width: `${STAGE_W}px`, height: `${STAGE_H}px`, transform: `scale(${k})` }"
          @pointerdown="onPointerDown"
          @pointerup="onPointerUp"
          @click.capture="onClickCapture"
        >
          <!-- 브래킷: 안쪽 좌반·우반 여백도 넘김 영역이다 (MVP-H02 보충) -->
          <span
            aria-hidden="true"
            class="absolute top-0 left-11 size-7 border-t-2 border-l-2 border-ink-mute"
          />
          <span
            aria-hidden="true"
            class="absolute top-0 right-11 size-7 border-t-2 border-r-2 border-ink-mute"
          />
          <span
            aria-hidden="true"
            class="absolute bottom-0 left-11 size-7 border-b-2 border-l-2 border-ink-mute"
          />
          <span
            aria-hidden="true"
            class="absolute right-11 bottom-0 size-7 border-r-2 border-b-2 border-ink-mute"
          />
          <div
            data-testid="carousel-prev-area"
            aria-hidden="true"
            class="absolute inset-y-0 left-0 w-1/2 cursor-pointer"
            @click="move(-1)"
          />
          <div
            data-testid="carousel-next-area"
            aria-hidden="true"
            class="absolute inset-y-0 right-0 w-1/2 cursor-pointer"
            @click="move(1)"
          />

          <div
            class="absolute top-8 left-18 h-137 w-109"
            :style="{ perspective: '1500px', perspectiveOrigin: '50% 45%' }"
          >
            <div
              v-for="(item, i) in items"
              :key="item.homeIndex"
              data-testid="etf-index-card"
              :data-position="positionOf(i)"
              :role="positionOf(i) === 'prev' || positionOf(i) === 'next' ? 'button' : undefined"
              :tabindex="positionOf(i) === 'prev' || positionOf(i) === 'next' ? 0 : undefined"
              :aria-label="
                positionOf(i) === 'prev' || positionOf(i) === 'next'
                  ? `${pad(i + 1)} ${HOME_INDEX_LABEL[item.homeIndex].name} 카드를 앞으로 가져오기`
                  : undefined
              "
              :aria-hidden="positionOf(i) === 'hidden' ? 'true' : undefined"
              :class="[
                'group absolute inset-0 rounded-2xl shadow-hero backface-hidden transform-3d focus-visible:outline-2 focus-visible:outline-offset-3 focus-visible:outline-focus',
                jumping.has(i)
                  ? 'transition-none'
                  : 'transition duration-400 ease-soft motion-reduce:transition-none',
                positionOf(i) === 'current' ? '' : 'cursor-pointer',
                positionOf(i) === 'hidden' ? 'pointer-events-none' : '',
              ]"
              :style="cardStyle(i)"
              @click="onCardClick(i)"
              @keydown.enter="onCardKey($event, i)"
              @keydown.space="onCardKey($event, i)"
              @pointerenter="hovered = i"
              @pointerleave="hovered = null"
            >
              <EtfIndexCard :item="item" :no="pad(i + 1)" :position="positionOf(i)" />
            </div>
          </div>
        </div>
      </div>

      <div
        data-testid="carousel-progress"
        aria-hidden="true"
        class="relative mt-6 h-0.5 rounded-full bg-line-strong"
        :style="{ width: `${436 * k}px` }"
      >
        <div
          class="absolute -top-px h-1 rounded-full bg-focus transition-transform duration-400 ease-soft motion-reduce:transition-none"
          :style="{ width: `${100 / count}%`, transform: `translateX(${index * 100}%)` }"
        />
      </div>
      <p
        data-testid="carousel-counter"
        aria-hidden="true"
        class="mt-5 font-mono text-20 font-semibold tracking-wide text-ink"
      >
        {{ counter }}
      </p>
      <p aria-live="polite" class="sr-only">{{ announcement }}</p>
    </template>
  </section>
</template>
