<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

import { activeHeaderNav, HEADER_NAV } from './headerNav'

const route = useRoute()
/** 활성 메뉴는 경로로 정한다. RouterLink 기본 활성 표시는 `/etf/*`를 알지 못하므로 쓰지 않는다 */
const active = computed(() => activeHeaderNav(route.path))
</script>

<template>
  <header class="border-b border-line-soft bg-surface">
    <div
      class="mx-auto flex max-w-6xl flex-wrap items-center gap-x-6 gap-y-3 px-4 py-3 desktop:flex-nowrap desktop:px-12"
    >
      <RouterLink
        to="/"
        aria-label="ssafy ETF 홈"
        class="flex-none rounded-sm text-18 font-extrabold tracking-tighter text-ink focus-visible:outline-2 focus-visible:outline-focus"
      >
        ssafy ETF
      </RouterLink>

      <!-- 데스크톱에서 폭이 모자라면 검색칸이 줄어든다. 메뉴 4개는 줄이지 않아 잘리지 않는다(#334) -->
      <div
        v-if="$slots.search"
        class="order-3 w-full desktop:order-none desktop:min-w-0 desktop:flex-1 desktop:max-w-sm"
      >
        <slot name="search" />
      </div>

      <nav
        aria-label="주 메뉴"
        class="order-4 w-full overflow-x-auto desktop:order-none desktop:ml-auto desktop:w-auto desktop:shrink-0"
      >
        <ul class="flex gap-4 desktop:gap-6">
          <li v-for="item in HEADER_NAV" :key="item.to">
            <RouterLink v-slot="{ href, navigate }" :to="item.to" custom>
              <a
                :href="href"
                :aria-current="active === item.to ? 'page' : undefined"
                :class="[
                  'inline-flex items-center gap-1.5 text-14 whitespace-nowrap hover:text-brand desktop:text-15',
                  active === item.to
                    ? 'font-extrabold text-ink'
                    : [item.emphasis ? 'font-bold' : 'font-semibold', 'text-ink-label'],
                ]"
                @click="navigate"
              >
                <!-- 강조는 버튼 모양이 아니라 accent 점 + 굵은 글자. accent 글자는 흰 바탕 대비가 AA에 못 미쳐 점에만 쓴다 -->
                <span
                  v-if="item.emphasis"
                  aria-hidden="true"
                  data-testid="nav-emphasis-dot"
                  class="size-1.5 flex-none rounded-full bg-accent"
                />{{ item.label }}</a
              >
            </RouterLink>
          </li>
        </ul>
      </nav>

      <div class="ml-auto flex flex-none items-center gap-2 desktop:ml-0">
        <slot name="account" />
      </div>
    </div>
  </header>
</template>
