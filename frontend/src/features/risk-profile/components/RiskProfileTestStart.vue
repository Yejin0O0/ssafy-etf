<script setup lang="ts">
import BaseButton from '@/shared/components/BaseButton.vue'
import peekLine from '@/assets/characters/peek-line.webp'
import { AXIS_LABELS } from '../axisLabels'

// 시작 화면 (MVP-T01). 목업 「ETF 탐색 홈 · 미니멀」의 테스트 시작 화면을 따른다
// hasAccountResult: 계정에 결과가 있는 회원에게 [내 결과 보기]를 보인다 (MVP-T06)
// needsLoginChoice: 지워진 로그인을 복원하지 못했을 때 로그인할지 비회원으로 할지 고르게 한다 (#153)
defineProps<{
  isLoading: boolean
  errorMessage: string
  hasAccountResult?: boolean
  needsLoginChoice?: boolean
}>()
defineEmits<{ start: []; login: []; continueAsGuest: [] }>()

const FACTS = [
  { title: '11문항', sub: '한 화면에 하나씩' },
  { title: '약 2분', sub: '언제든 이전으로' },
  { title: '로그인 없이', sub: '바로 시작' },
]
// 세 가지 기준과 양 끝 (테스트 콘텐츠 1절)
const AXES = Object.values(AXIS_LABELS)
</script>

<template>
  <div
    data-testid="test-start"
    class="mx-auto my-auto grid w-full max-w-6xl items-center gap-12 px-5 py-10 desktop:grid-cols-2 desktop:gap-16 desktop:px-12"
  >
    <section>
      <p class="flex items-center gap-2.5 text-15 text-ink">
        <span class="h-2.5 w-2.5 rounded-full bg-brand" /><b class="font-bold"
          >투자 스타일 테스트</b
        >
      </p>
      <h1 class="mt-3 text-30 leading-tight tracking-tighter text-ink desktop:text-44">
        <span class="block font-normal">나는 어떤</span>
        <strong class="block font-black">투자 스타일일까</strong>
      </h1>
      <p class="mt-5 text-16 text-ink-body desktop:text-18">
        정답은 없어요. 지금 내 마음 가는 대로 골라주세요.
      </p>
      <ul class="mt-8 grid grid-cols-3 border-y border-line">
        <li
          v-for="(fact, i) in FACTS"
          :key="fact.title"
          class="flex flex-col gap-0.5 py-4"
          :class="i > 0 && 'border-l border-line pl-4 desktop:pl-5'"
        >
          <b class="text-20 font-bold tracking-tight text-ink desktop:text-24">{{ fact.title }}</b>
          <span class="text-14 text-ink-sub">{{ fact.sub }}</span>
        </li>
      </ul>
      <p v-if="errorMessage" role="alert" class="mt-4 text-14 text-caution">{{ errorMessage }}</p>
      <div
        v-if="needsLoginChoice"
        data-testid="test-login-choice"
        role="alert"
        class="mt-6 rounded-xl border border-line p-5"
      >
        <p class="text-15 font-bold text-ink">로그인이 풀렸어요</p>
        <p class="mt-1 text-14 text-ink-body">
          로그인하면 결과가 계정에 저장돼요. 비회원으로 하면 이 탭에만 남아요.
        </p>
        <div class="mt-4 flex flex-wrap gap-2">
          <BaseButton @click="$emit('login')">로그인 후 진행</BaseButton>
          <BaseButton variant="secondary" @click="$emit('continueAsGuest')"
            >비회원으로 계속</BaseButton
          >
        </div>
      </div>
      <div class="mt-9 flex flex-wrap gap-3">
        <BaseButton
          v-if="!needsLoginChoice"
          size="lg"
          :disabled="isLoading"
          @click="$emit('start')"
        >
          {{ isLoading ? '불러오는 중…' : '시작하기 →' }}
        </BaseButton>
        <BaseButton
          v-if="hasAccountResult"
          data-testid="test-my-result"
          variant="secondary"
          size="lg"
          to="/test/result?view=account"
          >내 결과 보기</BaseButton
        >
        <BaseButton variant="secondary" size="lg" to="/">홈으로</BaseButton>
      </div>
    </section>

    <section class="relative mx-auto w-full max-w-md pt-10" aria-label="세 가지 기준">
      <img
        :src="peekLine"
        alt=""
        aria-hidden="true"
        class="absolute top-0 right-6 h-auto w-24 motion-safe:animate-peek-idle"
      />
      <div
        class="relative rounded-2xl bg-linear-to-b from-card to-card-deep p-7 text-white shadow-hero"
      >
        <p class="flex items-center gap-2 text-15 font-semibold">
          <span class="h-2 w-2 rounded-full bg-brand-line" />세 가지 기준 · 8가지 스타일
        </p>
        <ul class="mt-6">
          <li
            v-for="axis in AXES"
            :key="axis.name"
            class="flex items-center justify-between gap-3 border-t border-white/15 py-4 text-15"
          >
            <span>{{ axis.name }}</span>
            <span class="text-14 text-card-sub">
              <b class="text-white">{{ axis.ends[0] }}</b> ↔
              <b class="text-white">{{ axis.ends[1] }}</b>
            </span>
          </li>
        </ul>
      </div>
    </section>
  </div>
</template>
