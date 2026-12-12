<script setup lang="ts">
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSectionTitle from '@/shared/components/BaseSectionTitle.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'

import type { AiRecommendationCardView } from '../aiRecommendationCardView'
import AiRecommendationCardEtf from './AiRecommendationCardEtf.vue'

/**
 * 일반 목록 위 AI 추천 카드 영역 (MVP-L05·L06). 추천 요소가 없으면 ETF 대신 테스트 안내를,
 * 남은 ETF가 없으면 ETF 카드를 띄우지 않는다. 관심 ETF 반영 대기 안내는 그때도 남겨 관심 ETF를 조용히 무시하지 않는다. 3개만 보여 주고 더 보기는 없다.
 * 출처는 목록 상단에 한 번만 표시하므로 여기에는 두지 않는다 (MVP-L01).
 */
defineProps<{
  view: AiRecommendationCardView | null
  isPending: boolean
  isError: boolean
  /** 유형이 들어간 표시를 눌렀을 때 열 결과 페이지 */
  resultPath: string
}>()
defineEmits<{ retry: [] }>()

const PENDING_NOTICE = '관심 ETF는 준비가 끝나면 다음 추천부터 반영돼요.'
</script>

<template>
  <section v-if="isPending" aria-label="AI 추천" aria-busy="true" class="mb-6 grid gap-3">
    <BaseSkeleton shape="text" :lines="1" />
    <div class="grid gap-3 desktop:grid-cols-3">
      <BaseSkeleton v-for="n in 3" :key="n" shape="text" :lines="3" />
    </div>
  </section>
  <section v-else-if="isError" aria-label="AI 추천" class="mb-6">
    <BaseErrorState title="추천을 불러오지 못했어요" @retry="$emit('retry')" />
  </section>
  <section
    v-else-if="view && (view.kind !== 'hidden' || view.interestEtfPending)"
    aria-label="AI 추천"
    class="mb-6 grid gap-3"
  >
    <BaseSectionTitle title="AI 추천">
      <template v-if="view.reflection" #aside>
        <RouterLink
          v-if="view.reflectionLinksToResult"
          data-reflection
          :to="resultPath"
          class="underline-offset-2 hover:underline"
          >{{ view.reflection }}</RouterLink
        >
        <span v-else data-reflection>{{ view.reflection }}</span>
      </template>
    </BaseSectionTitle>
    <p v-if="view.interestEtfPending" data-pending class="text-13 text-ink-sub">
      {{ PENDING_NOTICE }}
    </p>

    <div
      v-if="view.kind === 'test-guide'"
      data-test-guide
      class="grid justify-items-start gap-2 rounded-2xl border border-line bg-surface p-5"
    >
      <b class="text-16 font-extrabold text-ink">나에게 맞는 ETF를 찾아볼까요?</b>
      <p class="text-14 text-ink-sub">투자 성향 테스트를 하면 맞는 ETF를 골라 드려요.</p>
      <BaseButton to="/test" size="sm">투자 성향 테스트 하기</BaseButton>
    </div>
    <ul
      v-else-if="view.kind === 'cards'"
      aria-label="AI 추천 ETF"
      class="grid gap-3 desktop:grid-cols-3"
    >
      <AiRecommendationCardEtf v-for="etf in view.items" :key="etf.ticker" :etf="etf" />
    </ul>
  </section>
</template>
