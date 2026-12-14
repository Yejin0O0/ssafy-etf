<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { authPagePath, useAuthStore } from '@/features/auth'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseCheckbox from '@/shared/components/BaseCheckbox.vue'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'
import LoginPromptDialog from '@/shared/components/LoginPromptDialog.vue'
import { useEtfRatingSync } from '../composables/useEtfRatingSync'
import { ratingSummary } from '../ratingSummary'
import type { EtfRatingValue } from '../types'

/**
 * ETF 평가 영역 (MVP-D08·D09). 보유 확인에 체크해야 좋아요/별로예요를 누를 수 있고, 같은 버튼을 다시 누르면 취소한다.
 * 상장폐지 ETF는 버튼도 결과도 없고 평가를 조회하지도 않는다. 비회원이 누르면 로그인 안내만 띄운다
 * (로그인 뒤 이어서 반영은 etf-detail/07).
 */
const props = defineProps<{
  ticker: string
  /** 상세의 상장 상태가 상장폐지인지 */
  isDelisted: boolean
}>()

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const rating = useEtfRatingSync(() => props.ticker, { enabled: () => !props.isDelisted })

const BUTTONS: { value: EtfRatingValue; label: string }[] = [
  { value: 'LIKE', label: '좋아요' },
  { value: 'DISLIKE', label: '별로예요' },
]

// 내 평가가 있으면 보유 확인을 켠 채로 시작한다. 로그인 상태나 종목이 바뀌면 이전 선택을 버리고 새 평가로 다시 정한다.
// 받아 둔 새 종목의 평가가 앞 종목과 같아 값이 바뀌지 않아도 다시 정하도록 한 감시에서 함께 본다
const isHoldingConfirmed = ref(false)
watch(
  [() => auth.generation, () => props.ticker, () => rating.result.value?.myRating],
  ([generation, ticker, mine], previous) => {
    const [previousGeneration, previousTicker] = previous ?? []
    if (generation !== previousGeneration || ticker !== previousTicker) {
      isHoldingConfirmed.value = Boolean(mine)
    } else if (mine) {
      isHoldingConfirmed.value = true
    }
  },
  { immediate: true },
)

const isLoginOpen = ref(false)
watch(rating.needsLogin, (needed) => {
  if (!needed) return
  isLoginOpen.value = true
  rating.clearNeedsLogin()
})

function press(value: EtfRatingValue) {
  if (!auth.isLoggedIn) {
    isLoginOpen.value = true
    return
  }
  rating.select(value)
}

function login() {
  // 로그인 뒤 이 화면으로 돌아온다(MVP-A03). 누른 평가를 이어서 반영하는 것은 etf-detail/07이다
  router.push(authPagePath('/login', route.fullPath))
}
</script>

<template>
  <section v-if="!isDelisted" data-area="rating" aria-labelledby="ds-rating" class="grid gap-3">
    <h2 id="ds-rating" class="text-18 font-extrabold text-ink">평가</h2>

    <div v-if="rating.isPending.value" class="rounded-xl bg-surface px-5 py-4">
      <BaseSkeleton shape="text" :lines="2" />
    </div>
    <BaseErrorState
      v-else-if="rating.isError.value"
      title="평가를 불러오지 못했어요"
      @retry="rating.refetch()"
    />
    <div v-else-if="rating.result.value" class="grid gap-3 rounded-xl bg-surface px-5 py-4">
      <div class="grid gap-0.5">
        <p data-testid="rating-summary" class="text-14 font-semibold text-ink">
          {{ ratingSummary(rating.result.value).text }}
        </p>
        <p
          v-if="ratingSummary(rating.result.value).demoNotice"
          data-testid="rating-demo"
          class="text-12 text-ink-mute"
        >
          {{ ratingSummary(rating.result.value).demoNotice }}
        </p>
      </div>

      <BaseCheckbox v-model="isHoldingConfirmed">이 ETF를 보유해 봤어요</BaseCheckbox>

      <div class="flex flex-wrap gap-2" role="group" aria-label="내 평가">
        <BaseButton
          v-for="button in BUTTONS"
          :key="button.value"
          size="sm"
          :variant="rating.myRating.value === button.value ? 'primary' : 'secondary'"
          :disabled="!isHoldingConfirmed"
          :aria-pressed="rating.myRating.value === button.value"
          :data-rating="button.value"
          @click="press(button.value)"
        >
          {{ button.label }}
        </BaseButton>
      </div>
    </div>

    <LoginPromptDialog
      v-model:is-open="isLoginOpen"
      reason="로그인하면 ETF를 평가할 수 있어요."
      @login="login"
    />
  </section>
</template>
