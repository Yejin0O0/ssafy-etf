<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'

import { HOME_INDEX_SCENE } from '../scenes/homeIndexScene'
import { PH, PW, type Lens, type Scene } from '../scenes/sceneKit'
import type { HomeIndex } from '../types'

// 메인 카드의 그림. 카드가 앞으로 올 때마다 등장 연출을 한 번 하고 멈춘다.
// 커서를 올린 동안만(lens) 다시 움직인다. 반복 움직임은 엿보는 캐릭터에만 쓴다는 디자인 시스템 규칙을 따른다.
// 움직임 줄이기 설정이면 완성된 그림 한 장만 그린다
const props = defineProps<{
  homeIndex: HomeIndex
  /** 커서 위치. 그림 좌표(0~PW, 0~PH)로 넘긴다. null이면 커서가 그림 밖에 있다 */
  pointer: { x: number; y: number } | null
}>()

const canvas = ref<HTMLCanvasElement>()
let scene: Scene = HOME_INDEX_SCENE[props.homeIndex]()
let ctx: CanvasRenderingContext2D | null = null
let frame = 0
let since = 0
/** 등장 연출이 끝나는 시간(초). 모든 그림의 등장이 이 안에 끝난다 */
const INTRO = 2.5
/** 그림이 움직인 시간만 쌓는 시계. 멈췄다 다시 움직여도 그림이 튀지 않는다 */
let clock = 0
let last = 0
const lens: Lens & { tx: number; ty: number; ton: number } = {
  x: -999,
  y: -999,
  on: 0,
  tx: -999,
  ty: -999,
  ton: 0,
}
const reduce =
  typeof matchMedia === 'function' ? matchMedia('(prefers-reduced-motion: reduce)') : null

function prepare() {
  const el = canvas.value
  ctx = el?.getContext('2d') ?? null
  if (!el || !ctx) return
  const dpr = Math.min(2, window.devicePixelRatio || 1)
  el.width = PW * dpr
  el.height = PH * dpr
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
}

function draw(now: number) {
  const dt = Math.min(0.05, (now - last) / 1000)
  last = now
  if (ctx) {
    const still = reduce?.matches ?? false
    lens.on += (lens.ton - lens.on) * 0.12
    lens.x += (lens.tx - lens.x) * 0.25
    lens.y += (lens.ty - lens.y) * 0.25
    clock += dt
    ctx.clearRect(0, 0, PW, PH)
    scene.draw(
      ctx,
      still ? 0 : clock,
      still ? 99 : (now - since) / 1000,
      still ? { x: -999, y: -999, on: 0 } : lens,
      still,
      still ? 0 : dt,
    )
  }
  // 움직임 줄이기면 정지 그림 한 장, 아니면 등장이 끝나고 커서도 떠나면 멈춘다
  const active = (now - since) / 1000 < INTRO || lens.ton > 0 || lens.on > 0.01
  frame = reduce?.matches || !active ? 0 : requestAnimationFrame(draw)
}

function restart() {
  cancelAnimationFrame(frame)
  last = performance.now()
  frame = requestAnimationFrame(draw)
}

watch(
  () => props.pointer,
  (p) => {
    if (!p) {
      lens.ton = 0
      return
    }
    lens.tx = p.x
    lens.ty = p.y
    if (lens.on < 0.05) {
      lens.x = p.x
      lens.y = p.y
    }
    lens.ton = 1
    if (!frame) restart()
  },
)
watch(
  () => props.homeIndex,
  (key) => {
    scene = HOME_INDEX_SCENE[key]()
    since = performance.now() + 180
    restart()
  },
)

onMounted(() => {
  prepare()
  since = performance.now() + 180
  last = performance.now()
  frame = requestAnimationFrame(draw)
})
// 보는 중에 움직임 줄이기 설정을 바꾸면 다시 그린다
reduce?.addEventListener?.('change', restart)
onBeforeUnmount(() => {
  cancelAnimationFrame(frame)
  reduce?.removeEventListener?.('change', restart)
})
</script>

<template>
  <canvas ref="canvas" aria-hidden="true" class="block size-full" />
</template>
