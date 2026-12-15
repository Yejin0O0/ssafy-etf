<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { authPagePath } from '@/features/auth'
import BaseHeartButton from '@/shared/components/BaseHeartButton.vue'
import LoginPromptDialog from '@/shared/components/LoginPromptDialog.vue'
import { useInterestEtfToggle } from '../composables/useInterestEtfToggle'

/** 상세 화면 하트 (MVP-W01·W02). 상장폐지 ETF도 관심 등록할 수 있다 */
const props = defineProps<{ ticker: string }>()

const route = useRoute()
const router = useRouter()
const interest = useInterestEtfToggle(() => props.ticker)

const isLoginOpen = ref(false)
// 같은 화면에서 다른 종목으로 바뀌면 앞 종목의 안내를 닫는다
watch(
  () => props.ticker,
  () => {
    isLoginOpen.value = false
  },
)
watch(interest.needsLogin, (needed) => {
  if (!needed) return
  isLoginOpen.value = true
  interest.clearNeedsLogin()
})

function login() {
  // 로그인 뒤 이 상세로 돌아온다. 누른 관심 등록은 이어가지 않는다 (MVP-A03)
  router.push(authPagePath('/login', route.fullPath))
}
</script>

<template>
  <BaseHeartButton
    :is-pressed="interest.isInterested.value"
    :disabled="!interest.canToggle.value"
    @toggle="interest.toggle()"
  />
  <LoginPromptDialog
    v-model:is-open="isLoginOpen"
    reason="로그인하면 관심 ETF에 담을 수 있어요."
    @login="login"
  />
</template>
