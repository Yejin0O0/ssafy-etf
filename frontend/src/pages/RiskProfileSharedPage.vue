<script setup lang="ts">
import { computed, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import BaseButton from '@/shared/components/BaseButton.vue'
import {
  findProfileTypeContent,
  isSharePreview,
  periodTag,
  readSharedResult,
  recordRiskProfileEvent,
  RESULT_DISCLAIMER,
  RiskProfileQuestionScreen,
  toChannel,
  topicTag,
} from '@/features/risk-profile'

// 공유 화면 (MVP-T09, routes.md /test/shared/{code}). 목업 「ETF 탐색 홈 · 미니멀」의 공유 화면을 따른다.
// 내용은 링크만으로 정해진다. 보낸 사람의 답변·근거·추천은 보여 주지 않는다
const route = useRoute()
const router = useRouter()

const shared = computed(() => {
  const code = route.params.code
  return readSharedResult(typeof code === 'string' ? code : undefined, route.query)
})
const content = computed(() =>
  shared.value ? findProfileTypeContent(shared.value.profileType) : null,
)

// 목업처럼 이름을 마지막 띄어쓰기에서 나눠 두 장의 종이에 붙인다
const nameParts = computed(() => {
  const name = content.value?.name ?? ''
  const at = name.lastIndexOf(' ')
  return at < 0 ? [name] : [name.slice(0, at), name.slice(at + 1)]
})

// 모르는 투자 기간·관심 분야는 그 태그만 뺀다 (MVP-T08·T09 보충)
const tags = computed(() => {
  const value = shared.value
  if (!value) return []
  return [
    value.investmentPeriod && periodTag(value.investmentPeriod),
    value.interestTopic && topicTag(value.interestTopic),
  ].filter((tag): tag is string => !!tag)
})

// 보내는 사람의 미리보기인지. 화면 이동 상태로 판단하고, 같은 화면을 다시 쓰는 이동마다 새로 읽는다 (MVP-T11)
const isPreview = computed(() => {
  void route.fullPath
  return isSharePreview(router.options.history.state)
})

// [나도 하러 가기]: 이 시작은 진입 경로 share이고, 링크의 ref를 유입 채널로 넘긴다 (MVP-T10).
// 보내는 사람의 미리보기에서 시작하면 홈에서 온 시작이다 (MVP-T11)
const startTo = computed(() => {
  if (isPreview.value) return { path: '/test' }
  const channel = toChannel(route.query.ref)
  return { path: '/test', query: channel ? { entry: 'share', ref: channel } : { entry: 'share' } }
})

// 유형 코드가 없거나 잘못되면 시작 화면으로 보낸다 (MVP-T09).
// 공유 화면이 뜰 때마다(다른 공유 화면으로 옮겨도) 조회를 남긴다. 링크의 ref가 유입 채널이고,
// 없거나 모르면 전체 집계에만 든다. 보내는 사람의 미리보기는 세지 않는다 (MVP-T11)
watch(
  () => route.fullPath,
  () => {
    if (!shared.value) {
      void router.replace('/test')
      return
    }
    if (isPreview.value) return
    const channel = toChannel(route.query.ref)
    void recordRiskProfileEvent({ eventType: 'share_view', ...(channel ? { channel } : {}) })
  },
  { immediate: true },
)

const TORN_TAPE = 'polygon(2% 8%,40% 0,98% 6%,100% 52%,97% 96%,55% 100%,3% 94%,0 48%)'
</script>

<template>
  <RiskProfileQuestionScreen exit-label="홈으로">
    <div v-if="shared && content" data-testid="shared-page" class="flex flex-col">
      <section
        aria-labelledby="shared-type-name"
        class="mt-8 grid items-center gap-8 desktop:mt-11 desktop:grid-cols-[minmax(0,1fr)_400px] desktop:gap-16"
      >
        <div>
          <p
            data-testid="shared-bubble"
            class="relative inline-block rounded-2xl bg-brand-soft px-5 py-3 text-16 font-bold text-ink after:absolute after:-bottom-2 after:left-7 after:size-4.5 after:rotate-45 after:rounded-[3px] after:bg-brand-soft desktop:text-18"
          >
            나는 이런 투자자래!
          </p>
          <h1
            id="shared-type-name"
            class="mt-7 flex flex-col items-start gap-2 text-30 leading-none font-black tracking-tighter text-ink desktop:text-44"
          >
            <span data-testid="shared-type-name" class="sr-only">{{ content.name }}</span>
            <span
              v-for="(part, i) in nameParts"
              :key="i"
              aria-hidden="true"
              :class="[
                'inline-block px-5 pt-2.5 pb-3',
                i === 0
                  ? content.tape === 'violet'
                    ? 'rotate-1 bg-tape-violet'
                    : 'rotate-1 bg-tape-lime'
                  : '-translate-x-1.5 -rotate-1 border border-line bg-surface',
              ]"
              :style="{ clipPath: TORN_TAPE }"
              >{{ part }}</span
            >
          </h1>
          <p
            v-if="content.tagline"
            data-testid="shared-tagline"
            class="mt-5 text-16 text-ink-body desktop:text-18"
          >
            {{ content.tagline }}
          </p>
          <p
            v-if="content.description"
            data-testid="shared-description"
            class="mt-3 text-15 leading-relaxed text-ink-body"
          >
            {{ content.description }}
          </p>
          <ul
            v-if="tags.length"
            class="mt-5 flex flex-wrap gap-2"
            aria-label="투자 기간과 관심 분야"
          >
            <li
              v-for="tag in tags"
              :key="tag"
              data-testid="shared-tag"
              class="inline-flex h-7.5 items-center rounded-full border-2 border-brand-line px-3 text-14 text-ink"
            >
              {{ tag }}
            </li>
          </ul>

          <div class="mt-9 border-t border-line pt-7">
            <h2 class="text-20 font-extrabold tracking-tight text-ink desktop:text-24">
              너는 어떤 투자 스타일일까?
            </h2>
            <p class="mt-2 text-15 text-ink-sub">
              11문항 · 약 2분 · 로그인 없이 바로 해볼 수 있어요.
            </p>
            <BaseButton
              data-testid="shared-start"
              size="lg"
              :to="startTo"
              class="mt-5 w-full desktop:w-auto desktop:min-w-55"
              >나도 하러 가기 →</BaseButton
            >
          </div>
          <p class="mt-4 text-13 text-ink-mute">보낸 사람의 답변이나 추천 상품은 보이지 않아요.</p>
        </div>

        <figure class="m-0 mx-auto w-full max-w-85 desktop:max-w-none">
          <img
            :src="content.image"
            :alt="`${content.name} 캐릭터`"
            width="560"
            height="560"
            class="block aspect-square size-full rounded-2xl bg-linear-160 from-tape-violet/40 to-brand-soft object-contain drop-shadow-xl"
          />
        </figure>
      </section>

      <p class="mt-14 text-13 text-ink-mute">{{ RESULT_DISCLAIMER }}</p>
    </div>
  </RiskProfileQuestionScreen>
</template>
