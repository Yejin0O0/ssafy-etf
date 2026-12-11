<script setup lang="ts">
import { computed, ref, watch } from 'vue'

import peekRest from '@/assets/characters/peek-peek.webp'
import peekWave from '@/assets/characters/peek-wave.webp'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import { EtfIndexCarousel, EtfIndexSummary, EtfSearchBox, useHomeEtfIndex } from '@/features/etf'

// 홈 랜딩 (MVP-H01, ADR 0032). 로그인·비회원이 같은 화면을 본다. 전역 헤더는 MVP-H03 이슈에서 바꾼다
const NAV = [
  { to: '/etfs', label: 'ETF 목록' },
  { to: '/community', label: '커뮤니티' },
]

const homeIndex = useHomeEtfIndex()
const items = computed(() => homeIndex.data.value?.items)
/** 지금 가운데 있는 캐러셀 카드. 히어로 요약이 같이 따라간다 (MVP-H02 보충) */
const current = ref(0)
const currentItem = computed(() => items.value?.[current.value])
// 날짜가 바뀌어 새 세트를 받으면 첫 카드부터 본다
watch(
  () => homeIndex.data.value?.baseDate,
  () => (current.value = 0),
)
</script>

<template>
  <AppLayout :nav="NAV" tone="page" fill>
    <template #search><EtfSearchBox /></template>
    <div
      data-testid="home-hero-row"
      class="my-auto grid grid-cols-1 gap-10 desktop:grid-cols-2 desktop:items-center desktop:gap-12"
    >
      <section aria-labelledby="home-title" class="grid gap-4 desktop:gap-6">
        <p class="text-13 font-bold text-ink-label">
          <span aria-hidden="true" class="text-brand">●</span> ETF INDEX · 대표 ETF 하나씩 살펴보기
        </p>
        <h1 id="home-title" class="text-30 font-black tracking-tighter text-ink desktop:text-44">
          나에게 맞는 ETF를 찾다
        </h1>
        <hr class="border-line" />
        <EtfIndexSummary data-testid="hero-card-summary" :item="currentItem" />
        <!-- 모바일은 두 버튼을 폭 가득 세로로 쌓고, 캐릭터가 아래 버튼에 걸터앉을 줄 간격을 둔다 -->
        <div
          data-testid="hero-cta-row"
          class="grid gap-3 pt-2 desktop:flex desktop:flex-wrap desktop:items-center desktop:gap-3 desktop:pt-10"
        >
          <!-- 모바일은 버튼을 붙여 쌓으니, 캐릭터가 칩 옆 빈자리로 주 버튼에 걸터앉는다 -->
          <span class="relative flex desktop:inline-flex">
            <BaseButton to="/etfs" size="lg" class="w-full desktop:w-auto"
              >ETF 탐색하기 →</BaseButton
            >
            <img
              data-testid="hero-character-mobile"
              :src="peekRest"
              alt=""
              aria-hidden="true"
              class="pointer-events-none absolute right-3 bottom-full w-20 origin-bottom translate-y-1 motion-safe:animate-peek-idle desktop:hidden"
            />
          </span>
          <!-- 엿보는 캐릭터가 서브 버튼에 걸터앉아 있다가, 버튼에 마우스나 포커스가 가면 손을 흔든다 -->
          <span data-testid="test-cta" class="group relative flex desktop:inline-flex">
            <BaseButton to="/test" variant="secondary" size="lg" class="w-full desktop:w-auto">
              투자 스타일 알아보기
            </BaseButton>
            <img
              data-testid="hero-character-rest"
              :src="peekRest"
              alt=""
              aria-hidden="true"
              class="pointer-events-none absolute right-1 bottom-full hidden w-24 desktop:block origin-bottom translate-y-1 motion-safe:animate-peek-idle group-hover:animate-none group-focus-within:animate-none transition duration-250 ease-soft group-hover:translate-y-2 group-hover:opacity-0 group-focus-within:translate-y-2 group-focus-within:opacity-0 motion-reduce:transition-none"
            />
            <img
              data-testid="hero-character-wave"
              :src="peekWave"
              alt=""
              aria-hidden="true"
              class="pointer-events-none absolute right-0 bottom-full hidden w-24 desktop:block origin-bottom translate-y-2.5 group-hover:motion-safe:animate-peek-wave group-focus-within:motion-safe:animate-peek-wave opacity-0 transition duration-250 ease-soft group-hover:translate-y-1 group-hover:opacity-100 group-focus-within:translate-y-1 group-focus-within:opacity-100 motion-reduce:transition-none"
            />
          </span>
        </div>
      </section>

      <EtfIndexCarousel
        v-model:index="current"
        :items="items"
        :is-pending="homeIndex.isPending.value"
        :is-error="homeIndex.isError.value"
        @retry="homeIndex.refetch()"
      />
    </div>

    <p class="mt-9 text-center text-12 text-ink-mute">
      상품명은 실제 ETF, 가격·수익률 등 숫자는 시연용 데이터예요
    </p>
  </AppLayout>
</template>
