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
import { savePendingRating, takePendingRating } from '../pendingRatingStorage'
import { ratingSummary } from '../ratingSummary'
import type { EtfRatingValue } from '../types'

/**
 * ETF 평가 영역 (MVP-D08·D09). 보유 확인에 체크해야 좋아요/별로예요를 누를 수 있고, 같은 버튼을 다시 누르면 취소한다.
 * 상장폐지 ETF는 버튼도 결과도 없고 평가를 조회하지도 않는다.
 * 비회원이 누르면 로그인 안내를 띄우고, [로그인]을 누를 때만 그 선택(ETF·버튼)을 탭에 두고 로그인 화면으로 보낸다.
 * 로그인하고 이 상세로 돌아오면 두었던 선택을 한 번 꺼내 같은 최종 상태 요청으로 반영한다 (#239, MVP-D08 보충).
 * 로그인을 취소한 선택을 지우는 것은 라우터 훅(pendingRatingGuard)이다.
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
/** 비회원이 로그인 안내를 띄우며 마지막으로 누른 버튼과 그 종목. [로그인]을 눌러야 저장한다 */
const guestChoice = ref<{ ticker: string; choice: EtfRatingValue } | null>(null)
// 같은 화면에서 다른 종목으로 바뀌면 앞 종목의 안내와 선택을 버린다. 앞 선택이 새 종목에 저장되지 않게 한다
watch(
  () => props.ticker,
  () => {
    guestChoice.value = null
    isLoginOpen.value = false
  },
)
watch(rating.needsLogin, (needed) => {
  if (!needed) return
  // 회원이 보내다 로그인이 끊긴 경우는 어떤 상태를 원했는지 확정할 수 없어 이어서 반영하지 않는다(#239 범위는 비회원)
  guestChoice.value = null
  isLoginOpen.value = true
  rating.clearNeedsLogin()
})

function press(value: EtfRatingValue) {
  if (!auth.isLoggedIn) {
    guestChoice.value = { ticker: props.ticker, choice: value }
    isLoginOpen.value = true
    return
  }
  rating.select(value)
}

function login() {
  // 로그인 뒤 이 화면으로 돌아온다(MVP-A03). 누른 평가는 탭에 두었다가 돌아오면 이어서 반영한다
  if (guestChoice.value !== null) savePendingRating(guestChoice.value)
  guestChoice.value = null
  router.push(authPagePath('/login', route.fullPath))
}

// 로그인하고 돌아왔으면 두었던 선택을 한 번 꺼내 반영한다. 상장폐지면 보내지 않고 지운다.
// 비회원이면 두고(취소 여부는 라우터 훅이 판단), 평가 조회 결과가 와야 반영한다
watch(
  [() => auth.isLoggedIn, () => rating.result.value, () => props.isDelisted],
  ([isLoggedIn, current, isDelisted]) => {
    if (isDelisted) {
      takePendingRating(props.ticker)
      return
    }
    if (!isLoggedIn || current === undefined) return
    const choice = takePendingRating(props.ticker)
    if (choice !== null) rating.apply(choice)
  },
  { immediate: true },
)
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
