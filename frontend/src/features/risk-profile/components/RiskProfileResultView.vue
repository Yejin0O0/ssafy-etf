<script setup lang="ts">
import { computed } from 'vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import { AXIS_LABELS, SIDE_PICKS } from '../axisLabels'
import {
  findProfileTypeContent,
  periodTag,
  RESULT_DISCLAIMER,
  topicTag,
} from '../profileTypeContent'
import type { RiskProfileAxis, RiskProfileResult } from '../types'
import { questionIllustration } from './questionIllustrations'
import RiskProfileShareSection from './RiskProfileShareSection.vue'

// 테스트 결과 (MVP-T05). 목업 「ETF 탐색 홈 · 미니멀」의 결과 화면을 따른다.
// 순서: 유형 + 태그 → 축별 근거 → (후보 3개, 07) → (공유, 08·09) → 다시 하기 → 고지
// 비회원 결과·계정 결과(MVP-T06)가 함께 쓰는 값만 받는다
const props = defineProps<{
  result: Pick<RiskProfileResult, 'profileType' | 'investmentPeriod' | 'interestTopic' | 'axes'>
  /** 저장된 문항 버전이 지금과 다르면 근거 자리에 다시 하기를 안내한다 (MVP-T06, 콘텐츠 5절) */
  questionVersionChanged?: boolean
  /** 회원이 계정에 저장하지 않은 탭의 결과를 보는 중이다 (MVP-T12 보충 5) */
  unsaved?: boolean
}>()

const AXIS_ORDER = Object.keys(AXIS_LABELS) as RiskProfileAxis['axis'][]
// 근거 카드 그림은 기준마다 결과를 가르는 돈 문항의 그림을 쓴다 (목업과 같음)
const AXIS_QUESTION: Record<RiskProfileAxis['axis'], string> = {
  SWING: 'q03',
  BASKET: 'q06',
  PAYOUT: 'q09',
}
const PICK_TONE = ['bg-tape-peach -rotate-2', 'bg-tape-lime rotate-1', 'bg-tape-violet -rotate-1']
// 메모 칩은 그림이 나온 뒤 하나씩 붙는다 (목업 결과 화면의 등장 순서)
const PICK_DELAY = ['0.9s', '1.05s', '1.2s']
// 찢은 종이 모양 (목업 결과 화면). 토큰으로 나타낼 수 없는 장식이라 style로 둔다
const TORN_CHIP =
  'polygon(2% 6%,30% 0,70% 4%,98% 1%,100% 50%,97% 96%,60% 100%,25% 96%,1% 100%,0 46%)'
const TORN_TAPE = 'polygon(2% 8%,40% 0,98% 6%,100% 52%,97% 96%,55% 100%,3% 94%,0 48%)'
const TORN_PAPER =
  'polygon(3% 6%,22% 1%,47% 4%,70% 0,96% 5%,99% 30%,97% 58%,100% 86%,92% 99%,64% 96%,38% 100%,12% 97%,0 80%,2% 52%,0 24%)'

// 콘텐츠에 없는 유형 코드가 와도 화면이 비지 않게 코드를 이름 자리에 둔다
const content = computed(() => findProfileTypeContent(props.result.profileType))
const name = computed(() => content.value?.name ?? props.result.profileType)
const tags = computed(() => [
  periodTag(props.result.investmentPeriod),
  topicTag(props.result.interestTopic),
])

// 세 기준을 흔들림-담는 방식-받는 방식 순서로 둔다. 응답 순서는 믿지 않는다
const axes = computed(() =>
  AXIS_ORDER.flatMap((key) => {
    const axis = props.result.axes.find((a) => a.axis === key)
    if (!axis) return []
    const sides = AXIS_LABELS[key].sides
    return [
      {
        key,
        code: axis.side,
        name: AXIS_LABELS[key].name,
        side: Object.hasOwn(sides, axis.side) ? (sides[axis.side] ?? axis.side) : axis.side,
        pick: SIDE_PICKS[axis.side],
        reason: axis.reason,
        illustration: questionIllustration(AXIS_QUESTION[key]),
      },
    ]
  }),
)

const axesWithPicks = computed(() => axes.value.filter((axis) => Array.isArray(axis.pick)))
</script>

<template>
  <div data-testid="result-page" class="flex flex-col pb-24">
    <!-- 아래 여백(pb-24): 화면 고정 [이미지 공유]·[공유하기] 줄(아래 16px + 높이 52px)이 맨 끝 고지를 가리지 않게 한다 -->
    <section
      aria-labelledby="result-type-name"
      class="mt-6 grid items-center gap-6 desktop:mt-10 desktop:grid-cols-2 desktop:gap-14"
    >
      <div>
        <p class="flex items-center gap-3">
          <span
            class="inline-flex h-7 items-center rounded-full border border-brand-line px-3 text-13 font-semibold text-ink"
            >내 투자 스타일</span
          >
          <span class="font-mono text-14 font-semibold tracking-wide text-ink-sub">{{
            result.profileType
          }}</span>
        </p>
        <p
          v-if="unsaved"
          data-testid="result-unsaved"
          class="mt-3 inline-flex rounded-full bg-caution-soft px-3 py-1 text-13 font-semibold text-caution"
        >
          계정에 저장되지 않은 결과예요
        </p>
        <h1
          id="result-type-name"
          data-testid="result-type-name"
          class="mt-4 text-30 leading-tight font-extrabold tracking-tighter text-ink desktop:text-44"
        >
          {{ name }}
        </h1>
        <p
          v-if="content?.tagline"
          data-testid="result-tagline"
          class="mt-3 text-16 text-ink-body desktop:text-18"
        >
          {{ content.tagline }}
        </p>
        <p
          v-if="content?.description"
          data-testid="result-description"
          class="mt-3 max-w-xl text-15 leading-relaxed text-ink-body desktop:text-16"
        >
          {{ content.description }}
        </p>
        <ul class="mt-6 flex flex-wrap gap-2.5" aria-label="세 가지 기준에서 고른 쪽">
          <li
            v-for="(axis, i) in axesWithPicks"
            :key="axis.key"
            data-testid="result-pick"
            :class="[
              'flex flex-col gap-0.5 px-4.5 pt-2.5 pb-3 text-ink motion-safe:animate-result-chip',
              PICK_TONE[i],
            ]"
            :style="{ clipPath: TORN_CHIP, animationDelay: PICK_DELAY[i] }"
          >
            <small class="text-12 font-semibold opacity-70">{{ axis.pick[0] }}</small>
            <b class="text-16 font-extrabold tracking-tight desktop:text-18">{{ axis.pick[1] }}</b>
          </li>
        </ul>
        <ul class="mt-5 flex flex-wrap gap-2" aria-label="투자 기간과 관심 분야">
          <li
            v-for="tag in tags"
            :key="tag"
            data-testid="result-tag"
            class="inline-flex h-7.5 items-center rounded-full border-2 border-brand-line px-3 text-14 text-ink"
          >
            {{ tag }}
          </li>
        </ul>
      </div>

      <figure
        v-if="content"
        data-testid="result-art"
        class="relative isolate m-0 mx-auto aspect-square w-full max-w-85 desktop:max-w-none"
      >
        <span
          aria-hidden="true"
          class="absolute inset-x-2 top-3 bottom-5 -z-10 bg-linear-160 from-tape-violet/40 to-brand-soft motion-safe:animate-result-paper"
          :style="{ clipPath: TORN_PAPER }"
        />
        <img
          :src="content.image"
          :alt="`${name} 캐릭터`"
          width="560"
          height="560"
          class="block size-full object-contain drop-shadow-xl motion-safe:animate-result-art"
        />
        <figcaption
          data-testid="result-art-label"
          :class="[
            'absolute bottom-2 left-1/2 -translate-x-1/2 -rotate-1 px-5.5 pt-2 pb-2.5 text-18 font-extrabold whitespace-nowrap text-ink italic motion-safe:animate-result-tape desktop:text-20',
            content.tape === 'violet' ? 'bg-tape-violet' : 'bg-tape-lime',
          ]"
          :style="{ clipPath: TORN_TAPE }"
        >
          {{ content.number }} {{ name }}
        </figcaption>
        <span
          class="absolute top-8 right-7 inline-flex h-8 items-center rounded-full bg-white/75 px-3 font-mono text-14 font-semibold text-ink"
          >{{ result.profileType }}</span
        >
      </figure>
    </section>

    <section
      v-if="questionVersionChanged"
      data-testid="result-version-changed"
      class="mt-14 flex flex-col items-start gap-4 rounded-2xl border-2 border-line bg-surface p-6 desktop:mt-22"
    >
      <p class="text-18 font-extrabold tracking-tight text-ink">
        문항이 바뀌었어요, 다시 해볼래요?
      </p>
      <BaseButton data-testid="result-version-restart" to="/test">다시 하기</BaseButton>
    </section>

    <section
      v-else
      data-testid="result-reasons"
      aria-labelledby="result-reasons-title"
      class="mt-14 desktop:mt-22"
    >
      <h2
        id="result-reasons-title"
        class="text-20 font-extrabold tracking-tight text-ink desktop:text-24"
      >
        이 답 때문에 이 유형이 나왔어요
      </h2>
      <p class="mt-2 text-14 text-ink-sub desktop:text-15">세 기준마다 고른 쪽이에요.</p>
      <div class="mt-6 grid gap-4.5 desktop:grid-cols-3">
        <article
          v-for="axis in axes"
          :key="axis.key"
          data-testid="result-axis-card"
          class="flex flex-col rounded-2xl border-2 border-line bg-surface p-5"
        >
          <span class="text-13 font-semibold text-ink-sub">{{ axis.name }}</span>
          <b class="mt-1 flex items-center gap-2 text-24 font-extrabold tracking-tighter text-ink">
            {{ axis.side }}
            <i
              class="rounded-md bg-brand px-1.5 py-0.5 font-mono text-12 font-semibold text-white not-italic"
              >{{ axis.code }}</i
            >
          </b>
          <!-- 장식 그림. 목업에서 옮긴 고정 SVG 문자열이라 v-html로 넣는다 -->
          <!-- eslint-disable-next-line vue/no-v-html -->
          <div
            v-if="axis.illustration"
            aria-hidden="true"
            class="-mx-1.5 mt-3 rounded-xl bg-page px-1 py-1.5"
            v-html="axis.illustration"
          />
          <p
            v-if="axis.reason"
            data-testid="result-reason"
            class="mt-2 text-15 leading-relaxed text-ink-body"
          >
            {{ axis.reason }}
          </p>
        </article>
      </div>
    </section>

    <!-- 유형 기반 후보 3개(MVP-L06 카드). 추천 도메인의 카드라 페이지가 채운다 -->
    <slot name="candidates" />

    <RiskProfileShareSection :result="result" />

    <div class="mt-12 flex flex-wrap items-center gap-3.5 border-t border-line pt-7">
      <!-- 문항 버전이 바뀐 결과는 위 안내 상자의 [다시 하기]만 둔다 -->
      <BaseButton
        v-if="!questionVersionChanged"
        data-testid="result-restart"
        variant="secondary"
        to="/test"
        >다시 하기</BaseButton
      >
      <BaseButton variant="secondary" to="/">홈으로</BaseButton>
    </div>

    <p data-testid="result-disclaimer" class="mt-7 text-13 text-ink-mute">
      {{ RESULT_DISCLAIMER }}
    </p>
  </div>
</template>
