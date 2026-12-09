<script setup lang="ts">
import peekRest from '@/assets/characters/peek-peek.webp'
import peekWave from '@/assets/characters/peek-wave.webp'
import AppLayout from '@/shared/components/AppLayout.vue'

// 홈 랜딩 (MVP-H01, ADR 0032). 로그인·비회원이 같은 화면을 본다. 전역 헤더는 MVP-H03 이슈에서 바꾼다
const NAV = [
  { to: '/etfs', label: 'ETF 목록' },
  { to: '/community', label: '커뮤니티' },
]
const LINK =
  'inline-flex h-12 items-center justify-center rounded-lg px-6 text-16 font-bold transition duration-200 ease-soft focus-visible:outline-2 focus-visible:outline-offset-3 focus-visible:outline-focus'
</script>

<template>
  <AppLayout :nav="NAV" tone="page" fill>
    <div
      data-testid="home-hero-row"
      class="my-auto grid gap-10 desktop:grid-cols-2 desktop:items-center desktop:gap-12"
    >
      <section aria-labelledby="home-title" class="grid gap-6">
        <p class="text-13 font-bold text-ink-label">
          <span aria-hidden="true" class="text-brand">●</span> ETF INDEX · 대표 ETF 하나씩 살펴보기
        </p>
        <h1 id="home-title" class="text-30 font-black tracking-tighter text-ink desktop:text-44">
          나에게 맞는 ETF를 찾다
        </h1>
        <hr class="border-line" />
        <!-- TODO(MVP-H02 캐러셀 FE): 지금 보이는 캐러셀 카드의 요약으로 바꾼다 -->
        <p data-testid="hero-card-summary" class="text-15 text-ink-sub">
          오늘의 ETF를 준비 중이에요
        </p>
        <div class="flex flex-wrap items-center gap-3 pt-16">
          <RouterLink to="/etfs" :class="[LINK, 'bg-ink text-white hover:opacity-90']">
            ETF 탐색하기 →
          </RouterLink>
          <!-- 엿보는 캐릭터가 서브 버튼에 걸터앉아 있다가, 버튼에 마우스나 포커스가 가면 손을 흔든다 -->
          <span data-testid="test-cta" class="group relative inline-flex">
            <RouterLink
              to="/test"
              :class="[LINK, 'border border-line bg-surface text-ink hover:border-brand-line']"
            >
              투자 스타일 알아보기
            </RouterLink>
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

      <!-- TODO(MVP-H02 캐러셀 FE): GET /api/v1/home/etf-index의 오늘의 INDEX 세트 캐러셀로 바꾼다 -->
      <section
        data-testid="home-carousel"
        aria-label="오늘의 ETF INDEX"
        class="grid min-h-96 place-items-center rounded-2xl bg-card p-8 text-center shadow-hero"
      >
        <p class="text-18 font-extrabold tracking-tight text-white">오늘의 ETF INDEX 준비 중</p>
      </section>
    </div>

    <p class="mt-9 text-center text-12 text-ink-mute">
      상품명은 실제 ETF, 가격·수익률 등 숫자는 시연용 데이터예요
    </p>
  </AppLayout>
</template>
