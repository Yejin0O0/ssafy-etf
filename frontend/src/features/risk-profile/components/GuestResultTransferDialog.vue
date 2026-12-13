<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useQueryClient } from '@tanstack/vue-query'

import { useAuthStore } from '@/features/auth'
import { ApiError, getErrorMessage, MemberAuthLostError } from '@/shared/api'
import BaseButton from '@/shared/components/BaseButton.vue'
import BaseDialog from '@/shared/components/BaseDialog.vue'
import { useToast } from '@/shared/composables/useToast'
import { riskProfileKeys } from '../api/riskProfileKeys'
import { useClaimGuestResult } from '../api/useClaimGuestResult'
import { isNoResult, useMyRiskProfileResult } from '../api/useMyRiskProfileResult'
import {
  clearGuestResult,
  clearTransferUncertain,
  forgetTransferResultId,
  isTransferUncertain,
  markTransferDeclined,
  markTransferUncertain,
} from '../guestResultStorage'
import { useGuestResultTransferRequest } from '../guestResultTransfer'

// 로그인·가입 뒤 비회원 결과를 계정에 저장할지 묻는 창 (MVP-T12 보충, ADR 0018). App.vue에 한 번 둔다.
// 로그인 성공과 저장 성공은 별개라, 어떤 실패에도 로그인 상태는 건드리지 않는다
const request = useGuestResultTransferRequest()
const auth = useAuthStore()
const account = useMyRiskProfileResult(
  computed(() => request.value !== null),
  { retry: false },
)
const claim = useClaimGuestResult()
const queryClient = useQueryClient()
const toast = useToast()
const notice = ref('')
/** 저장 요청을 보냈지만 응답을 받지 못함. 서버에는 저장됐을 수 있다. 다시 물을 때도 탭 기록으로 이어진다 */
const isSaveUncertain = computed(() => {
  void uncertainVersion.value
  const current = request.value
  return current !== null && isTransferUncertain(current.memberId, current.resultId)
})
// 탭 기록은 반응형이 아니라 바꿀 때마다 올려 다시 읽게 한다
const uncertainVersion = ref(0)
function setUncertain(memberId: string, resultId: string, uncertain: boolean) {
  if (uncertain) markTransferUncertain(memberId, resultId)
  else clearTransferUncertain(memberId, resultId)
  uncertainVersion.value++
}

/** 계정에 결과가 없음이 확인됨 */
const hasNoAccountResult = computed(() => account.isError.value && isNoResult(account.error.value))
const hasAccountResult = computed(() => account.isSuccess.value)
/** 계정 결과를 확인하지 못함. 덮어쓸지 정할 수 없어 저장을 막는다 (MVP-T12 보충 2) */
const isAccountUnknown = computed(() => account.isError.value && !hasNoAccountResult.value)
const isChecking = computed(() => account.isFetching.value)
const canSave = computed(
  () =>
    !isChecking.value &&
    !claim.isPending.value &&
    (hasAccountResult.value || hasNoAccountResult.value),
)

// 묻는 동안 다른 탭에서 계정이 바뀌거나 로그아웃되면 그 계정에 묻던 것을 끝낸다. 이전도, 저장하지 않기 기록도 하지 않는다
watch(
  () => auth.memberId,
  (memberId) => {
    if (request.value && memberId !== request.value.memberId) finish()
  },
)

// 새로 물을 때마다 앞의 안내를 지운다
watch(
  () => request.value?.resultId,
  () => {
    notice.value = ''
  },
)

// Esc·바깥 누르기로 닫으면 [저장하지 않기]로 본다. 저장 중에는 닫지 않는다
const isOpen = computed({
  get: () => request.value !== null,
  set: (open) => {
    if (!open && !claim.isPending.value) decline()
  },
})

function finish() {
  request.value?.finish()
}

function decline() {
  const current = request.value
  if (!current) return
  if (isSaveUncertain.value) {
    // 앞서 보낸 저장이 서버에서 끝났을 수 있으니 저장하지 않았다고 단정하지 않고, 다음 로그인 때 다시 묻는다.
    // 다시 [저장]하면 같은 회원의 재요청이라 이미 저장된 결과를 받는다
    toast.show(
      '계정에 저장됐는지 확인하지 못했어요. 이 탭에서 다시 로그인하면 다시 확인할 수 있어요.',
    )
    finish()
    return
  }
  markTransferDeclined(current.memberId, current.resultId)
  toast.show('계정에 저장하지 않았어요. 이 탭을 닫으면 결과가 사라져요.')
  finish()
}

async function save() {
  const current = request.value
  if (!current || !canSave.value || auth.memberId !== current.memberId) return
  notice.value = ''
  // 사용자가 본 계정 결과의 버전. 결과 없음을 봤으면 null
  const expectedVersion = hasAccountResult.value ? account.data.value!.version : null
  const memberAuthGeneration = auth.generation
  // 보내기 전에 응답을 못 받은 저장으로 먼저 남긴다. 응답 전에 인증이 바뀌어 응답을 버려도 남아,
  // 서버 응답으로 확정될 때까지 [저장하지 않기]를 저장하지 않았다고 단정하지 않는다
  const wasUncertain = isSaveUncertain.value
  setUncertain(current.memberId, current.resultId, true)
  try {
    await claim.mutateAsync({
      body: { resultId: current.resultId, expectedVersion },
      memberAuthGeneration,
    })
  } catch (error) {
    // 보내기 전에 인증이 바뀌어 보내지 않았다: 이번에 남긴 기록만 되돌린다
    if (error instanceof MemberAuthLostError && !wasUncertain) {
      setUncertain(current.memberId, current.resultId, false)
    }
    if (request.value !== current) return
    if (error instanceof MemberAuthLostError || auth.generation !== memberAuthGeneration) {
      finish()
      return
    }
    if (error instanceof ApiError && error.code === 'RISK_PROFILE_RESULT_VERSION_CHANGED') {
      // 덮어쓰지 않고 지금 계정 결과를 다시 보여 준 뒤 다시 고르게 한다
      // 서버가 덮어쓰지 않았다고 확정했으니 앞서 응답을 못 받은 요청도 저장되지 않은 것이다
      setUncertain(current.memberId, current.resultId, false)
      notice.value = getErrorMessage(error)
      await account.refetch()
      return
    }
    if (
      error instanceof ApiError &&
      (error.code === 'RISK_PROFILE_GUEST_RESULT_UNAVAILABLE' || error.code === 'INVALID_INPUT')
    ) {
      // 확정 거부(형식이 틀린 resultId도 다시 보내 봐야 같다): 계정 결과는 그대로고, 이전용 resultId만 지운다.
      // 결과 화면은 탭 결과를 계속 보여 준다
      // 서버가 저장하지 않았다고 확정했다
      setUncertain(current.memberId, current.resultId, false)
      forgetTransferResultId()
      toast.show(getErrorMessage(new ApiError(410, 'RISK_PROFILE_GUEST_RESULT_UNAVAILABLE', [])))
      finish()
      return
    }
    // 응답 유실·서버 오류: 저장됐는지 모르니 결과를 지우지 않고 같은 resultId로 다시 보내게 한다.
    // 응답을 못 받은 저장 기록은 보내기 전에 남겼다
    notice.value = '저장하지 못했어요. 다시 시도해 주세요.'
    return
  }
  if (request.value !== current) return
  if (auth.generation !== memberAuthGeneration) {
    finish()
    return
  }
  setUncertain(current.memberId, current.resultId, false)
  clearGuestResult()
  // 계정 결과 조회를 다시 읽는다. 회원 추천 카드는 서버가 계정 결과로 만들고, 원래 화면으로 가면 새로 받는다
  void queryClient.invalidateQueries({ queryKey: riskProfileKeys.all })
  toast.show('테스트 결과를 계정에 저장했어요.')
  finish()
}
</script>

<template>
  <BaseDialog v-model:is-open="isOpen" title="방금 테스트한 결과를 계정에 저장할까요?">
    <div class="mt-3 grid gap-2 text-15 text-ink-body">
      <p v-if="isChecking" role="status">계정에 저장된 결과를 확인하고 있어요.</p>
      <div v-else-if="isAccountUnknown" class="grid justify-items-start gap-2">
        <p role="alert">계정에 저장된 결과를 확인하지 못했어요. 다시 시도해 주세요.</p>
        <BaseButton variant="text" size="sm" @click="account.refetch()">다시 시도</BaseButton>
      </div>
      <p v-else-if="hasAccountResult">
        계정에 저장된 결과가 있어요. 저장하면 그 결과 대신 방금 결과로 바뀌어요.
      </p>
      <p v-if="notice" role="alert" class="font-semibold text-caution">{{ notice }}</p>
    </div>
    <template #actions>
      <BaseButton variant="secondary" :disabled="claim.isPending.value" @click="decline">
        저장하지 않기
      </BaseButton>
      <BaseButton :disabled="!canSave" @click="save">저장</BaseButton>
    </template>
  </BaseDialog>
</template>
