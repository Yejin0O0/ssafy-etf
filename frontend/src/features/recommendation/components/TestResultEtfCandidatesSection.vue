<script setup lang="ts">
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'

import type { AiRecommendationCardItem } from '../types'
import AiRecommendationCardEtf from './AiRecommendationCardEtf.vue'

/**
 * 테스트 결과 페이지의 유형 기반 후보 (MVP-T05·L06). AI 추천 카드와 같은 카드로 최대 3개를 보여 주고 더 보기는 없다.
 * 목록 화면 밖이라 카드 영역 위에 출처를 한 번 표시한다. 후보가 없으면 영역을 그리지 않는다.
 * 선정 이유는 Next(MVP-L07)라 목업의 '고른 이유' 안내는 두지 않는다.
 */
defineProps<{
  /** 유형 이름. 제목은 목업처럼 '{유형 이름} 스타일 ETF'다 */
  typeName: string
  items: AiRecommendationCardItem[] | null
  isPending: boolean
  isError: boolean
}>()
defineEmits<{ retry: []; select: [ticker: string] }>()

const SOURCE = '출처: 한국거래소 통계정보, 제로인(ETFro)'
</script>

<template>
  <section
    v-if="isPending"
    data-testid="result-candidates"
    aria-label="유형 기반 후보"
    aria-busy="true"
    class="mt-14 grid gap-3 desktop:mt-22"
  >
    <BaseSkeleton shape="text" :lines="1" />
    <div class="grid gap-3 desktop:grid-cols-3">
      <BaseSkeleton v-for="n in 3" :key="n" shape="text" :lines="3" />
    </div>
  </section>
  <section
    v-else-if="isError"
    data-testid="result-candidates"
    aria-label="유형 기반 후보"
    class="mt-14 desktop:mt-22"
  >
    <BaseErrorState title="후보를 불러오지 못했어요" @retry="$emit('retry')" />
  </section>
  <section
    v-else-if="items && items.length > 0"
    data-testid="result-candidates"
    aria-labelledby="result-candidates-title"
    class="mt-14 desktop:mt-22"
  >
    <h2
      id="result-candidates-title"
      class="text-20 font-extrabold tracking-tight text-ink desktop:text-24"
    >
      {{ typeName }} 스타일 ETF
    </h2>
    <p class="mt-2 text-14 text-ink-sub desktop:text-15">테스트 답으로 고른 후보예요.</p>
    <p class="mt-4 text-12 text-ink-mute">{{ SOURCE }}</p>
    <ul aria-label="유형 기반 후보 ETF" class="mt-3 grid gap-3 desktop:grid-cols-3">
      <AiRecommendationCardEtf
        v-for="etf in items"
        :key="etf.ticker"
        :etf="etf"
        @select="$emit('select', $event)"
      />
    </ul>
  </section>
</template>
