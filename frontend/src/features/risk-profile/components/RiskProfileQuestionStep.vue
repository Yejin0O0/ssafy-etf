<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import BaseButton from '@/shared/components/BaseButton.vue'
import peekLine from '@/assets/characters/peek-line.webp'
import type { RiskProfileQuestion } from '../types'
import { questionIllustration } from './questionIllustrations'

// 한 화면에 한 문항 (MVP-T02·T03). 목업의 문항 화면(주황 진행선 · 밑줄 선택지)을 따른다
const props = defineProps<{
  question: RiskProfileQuestion
  number: number
  total: number
  selectedOptionId?: string
  canGoBack: boolean
  isLast: boolean
  canSubmit: boolean
}>()
defineEmits<{ choose: [optionId: string]; back: []; submit: [] }>()

const progressText = computed(() => `${String(props.number).padStart(2, '0')} / ${props.total}`)
const progressWidth = computed(() => `${(props.number / props.total) * 100}%`)
const illustration = computed(() => questionIllustration(props.question.questionId))
// 답을 고르면 선택지 버튼이 바뀌어 포커스를 잃는다. 새 질문 제목으로 옮겨 스크린 리더가 읽게 한다
const heading = ref<HTMLHeadingElement | null>(null)
watch(
  () => props.question.questionId,
  async () => {
    await nextTick()
    heading.value?.focus()
  },
)
const optionColumns = computed(() =>
  props.question.options.length === 3 ? 'desktop:grid-cols-3' : 'desktop:grid-cols-2',
)
</script>

<template>
  <div
    class="mt-6 grid grid-cols-[auto_1fr] items-center gap-4 desktop:mt-10 desktop:gap-5"
    data-testid="question-progress"
  >
    <span class="font-mono text-16 font-bold text-ink desktop:text-20">{{ progressText }}</span>
    <div class="h-0.5 rounded-full bg-brand-line" aria-hidden="true">
      <div
        class="h-full rounded-full bg-accent transition-all duration-400 ease-soft"
        :style="{ width: progressWidth }"
      />
    </div>
  </div>

  <div
    class="grid items-center gap-4 border-b-2 border-line pt-6 pb-5 desktop:grid-cols-2 desktop:gap-10 desktop:pt-9 desktop:pb-7"
  >
    <h2
      ref="heading"
      data-testid="question-text"
      tabindex="-1"
      class="outline-none text-24 leading-snug font-extrabold tracking-tighter text-ink desktop:text-30"
    >
      {{ question.text }}
    </h2>
    <!-- 장식 그림. 목업에서 옮긴 고정 SVG 문자열이라 v-html로 넣는다 -->
    <!-- eslint-disable-next-line vue/no-v-html -->
    <div
      v-if="illustration"
      data-testid="question-illustration"
      class="mx-auto w-full max-w-80 desktop:max-w-96"
      v-html="illustration"
    />
  </div>

  <ul class="grid grid-cols-1 desktop:gap-x-12" :class="optionColumns">
    <li v-for="option in question.options" :key="option.optionId">
      <button
        type="button"
        class="group relative flex min-h-20 w-full items-center gap-4 border-b-2 py-5 pr-24 text-left text-16 font-extrabold tracking-tight text-ink transition duration-200 ease-soft desktop:min-h-28 desktop:items-end desktop:text-20"
        :class="
          selectedOptionId === option.optionId
            ? 'border-brand'
            : 'border-brand-line hover:border-brand'
        "
        :aria-pressed="selectedOptionId === option.optionId"
        @click="$emit('choose', option.optionId)"
      >
        <span class="flex-1">{{ option.text }}</span>
        <span aria-hidden="true" class="transition duration-200 ease-soft group-hover:translate-x-1"
          >→</span
        >
        <!-- 밑줄 위로 캐릭터가 고개를 내민다. 고른 답에서는 계속 내밀고 있다 -->
        <span
          aria-hidden="true"
          class="pointer-events-none absolute right-3 bottom-0 h-14 w-20 overflow-hidden"
        >
          <img
            :src="peekLine"
            alt=""
            class="absolute bottom-0 left-1 h-auto w-18 transition duration-400 ease-soft"
            :class="
              selectedOptionId === option.optionId
                ? 'translate-y-0'
                : 'translate-y-full group-hover:translate-y-0 group-focus-visible:translate-y-0'
            "
          />
        </span>
      </button>
    </li>
  </ul>

  <div class="flex flex-wrap items-center justify-between gap-4 pt-8">
    <button
      type="button"
      class="text-15 font-extrabold text-ink underline decoration-2 underline-offset-4 hover:text-brand disabled:opacity-35"
      :disabled="!canGoBack"
      @click="$emit('back')"
    >
      ← 이전 질문으로
    </button>
    <BaseButton v-if="isLast" size="lg" :disabled="!canSubmit" @click="$emit('submit')">
      결과 보기 →
    </BaseButton>
    <p v-else class="text-14 text-ink-sub">선택하면 다음 질문으로 넘어가요</p>
  </div>
</template>
