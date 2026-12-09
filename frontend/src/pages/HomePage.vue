<script setup lang="ts">
import { computed, ref, watch } from 'vue'

import peekRest from '@/assets/characters/peek-peek.webp'
import peekWave from '@/assets/characters/peek-wave.webp'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import { EtfIndexCarousel, EtfIndexSummary, useHomeEtfIndex } from '@/features/etf'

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
    <div
      data-testid="home-hero-row"
      class="my-auto grid grid-cols-1 gap-10 desktop:grid-cols-2 desktop:items-center desktop:gap-12"
    >
      <section aria-labelledby="home-title" class="grid gap-6">
        <p class="text-13 font-bold text-ink-label">
          <span aria-hidden="true" class="text-brand">●</span> ETF INDEX · 대표 ETF 하나씩 살펴보기
        </p>
        <h1 id="home-title" class="text-30 font-black tracking-tighter text-ink desktop:text-44">
          나에게 맞는 ETF를 찾다
        </h1>
        <hr class="border-line" />
        <EtfIndexSummary data-testid="hero-card-summary" :item="currentItem" />
        <!-- 모바일에서 버튼이 두 줄로 접히면 캐릭터가 윗 버튼을 가리지 않게 줄 간격을 둔다 -->
        <div class="flex flex-wrap items-center gap-x-3 gap-y-16 pt-10 desktop:gap-y-3">
          <BaseButton to="/etfs" size="lg">ETF 탐색하기 →</BaseButton>
          <!-- 엿보는 캐릭터가 서브 버튼에 걸터앉아 있다가, 버튼에 마우스나 포커스가 가면 손을 흔든다 -->
          <span data-testid="test-cta" class="group relative inline-flex">
            <BaseButton to="/test" variant="secondary" size="lg">투자 스타일 알아보기</BaseButton>
            <img
              data-testid="hero-character-rest"
              :src="peekRest"
              alt=""
              aria-hidden="true"
              class="pointer-events-none absolute right-1 bottom-full w-24 origin-bottom translate-y-1 motion-safe:animate-peek-idle group-hover:animate-none group-focus-within:animate-none transition duration-250 ease-soft group-hover:translate-y-2 group-hover:opacity-0 group-focus-within:translate-y-2 group-focus-within:opacity-0 motion-reduce:transition-none"
            />
            <img
              data-testid="hero-character-wave"
              :src="peekWave"
              alt=""
              aria-hidden="true"
              class="pointer-events-none absolute right-0 bottom-full w-24 origin-bottom translate-y-2.5 group-hover:motion-safe:animate-peek-wave group-focus-within:motion-safe:animate-peek-wave opacity-0 transition duration-250 ease-soft group-hover:translate-y-1 group-hover:opacity-100 group-focus-within:translate-y-1 group-focus-within:opacity-100 motion-reduce:transition-none"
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
