<script setup lang="ts">
import { inject } from 'vue'

import AppHeader from './AppHeader.vue'
import { APP_HEADER_PARTS } from './appHeaderParts'

// 모든 화면이 같은 전역 헤더(MVP-H03)를 쓴다. 검색·계정은 앱이 appHeaderParts로 넘긴 도메인 부품으로 채운다
const parts = inject(APP_HEADER_PARTS, null)
withDefaults(
  defineProps<{
    /** surface: 흰 바탕(테스트·결과·로그인), page: 정보 화면 바탕(둘러보기·상세·커뮤니티) */
    tone?: 'surface' | 'page'
    /** main이 헤더 아래 남은 높이를 채운다. 첫 화면을 꽉 채우는 홈 랜딩용 */
    fill?: boolean
  }>(),
  { tone: 'surface', fill: false },
)
</script>

<template>
  <div :class="['min-h-svh', tone === 'page' ? 'bg-page' : 'bg-surface', fill && 'flex flex-col']">
    <a
      href="#main"
      class="sr-only focus:not-sr-only focus:fixed focus:top-2 focus:left-2 focus:z-50 focus:rounded-md focus:bg-ink focus:px-4 focus:py-2 focus:text-14 focus:font-bold focus:text-white"
      >본문으로 건너뛰기</a
    >
    <AppHeader>
      <template v-if="parts" #search>
        <!-- Enter는 검색창이 처리한다. form은 검색 영역(role=search)을 알리는 데만 쓴다 -->
        <form role="search" @submit.prevent>
          <component :is="parts.search" />
        </form>
      </template>
      <template v-if="parts" #account><component :is="parts.account" /></template>
    </AppHeader>
    <main
      id="main"
      tabindex="-1"
      :class="[
        'mx-auto max-w-6xl px-4 py-6 focus:outline-none desktop:px-12 desktop:py-8',
        fill && 'flex w-full flex-1 flex-col',
      ]"
    >
      <slot />
    </main>
  </div>
</template>
