<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { authPagePath, useAuthStore } from '@/features/auth'
import {
  TestResultEtfCandidatesSection,
  useTestResultEtfCandidates,
} from '@/features/recommendation'
import {
  findProfileTypeContent,
  isNoResult,
  pickResultSource,
  readGuestResult,
  recordRiskProfileEvent,
  reportResultReached,
  takeMemberSubmission,
  takeResultReached,
  RiskProfileQuestionScreen,
  RiskProfileResultView,
  useLostLogin,
  useMyRiskProfileResult,
} from '@/features/risk-profile'
import { getErrorMessage } from '@/shared/api'
import BaseErrorState from '@/shared/components/BaseErrorState.vue'
import BaseSkeleton from '@/shared/components/BaseSkeleton.vue'

// 테스트 결과 페이지 (MVP-T05·T06, routes.md /test/result). 문항 화면과 같은 틀을 쓴다(목업 결과 화면)
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

// 진입마다 볼 결과를 고른다(MVP-T06 표). 회원의 계정 결과 선택은 주소의 view=account로 남는다
// 탭의 비회원 결과는 반응형 값이 아니라서, 주소나 로그인 상태가 바뀔 때마다 다시 읽는다
const guestResult = computed(() => {
  void route.fullPath
  void auth.generation
  return readGuestResult()
})
const source = computed(() =>
  pickResultSource({
    isLoggedIn: auth.isLoggedIn,
    view: route.query.view,
    hasGuestResult: guestResult.value !== null,
  }),
)

const submissionGeneration = auth.generation
const submitted =
  route.query.view === 'account' && route.query.submitted === '1'
    ? takeMemberSubmission(submissionGeneration)
    : null
const submittedResult = computed(() =>
  auth.isLoggedIn &&
  auth.generation === submissionGeneration &&
  route.query.view === 'account' &&
  route.query.submitted === '1'
    ? submitted
    : null,
)
const account = useMyRiskProfileResult(
  computed(() => source.value === 'account' && submittedResult.value === null),
)
// 다른 탭이나 방금 제출로 계정 결과가 바뀌었을 수 있다. 이 화면에서 새로 읽기에 성공한 값만 보여 준다.
// 다시 읽기에 실패하면 캐시에 남은 예전 결과를 방금 결과처럼 보여 주지 않는다
const accountResult = computed(() =>
  account.isFetchedAfterMount.value && !account.isError.value ? (account.data.value ?? null) : null,
)
const accountFailure = computed(() => {
  const error = account.error.value
  return error && !isNoResult(error) ? error : null
})

const shown = computed(() => {
  if (source.value !== 'account') {
    return guestResult.value ? { result: guestResult.value, questionVersionChanged: false } : null
  }
  if (submittedResult.value) return { result: submittedResult.value, questionVersionChanged: false }
  const result = accountResult.value
  return result ? { result, questionVersionChanged: result.questionVersionChanged } : null
})

// 유형 기반 후보는 화면에 보이는 결과의 값으로 고른다. 회원이어도 계정 결과를 다시 읽지 않는다 (MVP-T05)
const candidates = useTestResultEtfCandidates(() => shown.value?.result ?? null)
const typeName = computed(() => {
  const profileType = shown.value?.result.profileType ?? ''
  return findProfileTypeContent(profileType)?.name ?? profileType
})
function selectCandidate(etfTicker: string) {
  void recordRiskProfileEvent({ eventType: 'candidate_click', etfTicker })
}

// 계정 결과를 읽거나 보는 중 자동 인증 실패로 로그인이 지워지면, 시작 화면 대신 로그인 화면으로 보낸다.
// 로그인 뒤에는 계정 결과 주소로 돌아와 새로 읽는다. 방금 제출 응답(submitted)은 이전 로그인 것이라 넘기지 않는다 (#153)
const lostLogin = useLostLogin()
const ACCOUNT_RESULT_PATH = '/test/result?view=account'
const showsAccount = ref(false)
watch(
  source,
  (value) => {
    if (auth.isLoggedIn) showsAccount.value = value === 'account'
  },
  { immediate: true },
)
const needsLogin = computed(() => lostLogin.value && showsAccount.value)
watch(needsLogin, (value) => {
  if (value) void router.replace(authPagePath('/login', ACCOUNT_RESULT_PATH))
})

// 볼 결과가 없으면(탭에 결과가 없거나, 계정에 결과가 없거나, 보는 중에 로그인 상태가 바뀌면) 시작 화면으로 보낸다.
// 계정 결과 없음(RISK_PROFILE_RESULT_NOT_FOUND)은 오류가 아니라서 안내 없이 보낸다
const hasNothing = computed(() => {
  if (auth.isFollowingSession || submittedResult.value || needsLogin.value) return false
  return source.value === 'account' ? isNoResult(account.error.value) : guestResult.value === null
})
watch(
  hasNothing,
  (value) => {
    if (value) void router.replace('/test')
  },
  { immediate: true },
)

// 목업처럼 헤더에 로그인 자리를 둔다. 로그인하면 이 결과 화면으로 돌아온다
const headerAccount = computed(() =>
  auth.isLoggedIn
    ? { to: '/me', label: '내 정보' }
    : { to: authPagePath('/login', route.fullPath), label: '로그인' },
)

// 테스트 화면에서 방금 넘어와 결과를 그렸을 때만 결과 도달을 남긴다 (MVP-T11 보충).
// 계정 결과를 다시 읽는 동안에는 이 화면이 시도 ID를 보관한다. 화면을 나가면 함께 사라진다.
let reachedAttempt = takeResultReached()
const reachedPath = route.fullPath
function reportWhenShown() {
  if (!reachedAttempt) return
  if (
    hasNothing.value ||
    route.fullPath !== reachedPath ||
    auth.generation !== submissionGeneration
  ) {
    reachedAttempt = null
    return
  }
  if (shown.value) {
    reportResultReached(reachedAttempt)
    reachedAttempt = null
  }
}
onMounted(reportWhenShown)
watch([shown, hasNothing, () => route.fullPath, () => auth.generation], reportWhenShown, {
  flush: 'post',
})
</script>

<template>
  <RiskProfileQuestionScreen exit-label="홈으로">
    <template #account>
      <RouterLink
        data-testid="header-account"
        :to="headerAccount.to"
        class="text-14 font-bold text-ink-label hover:text-brand"
        >{{ headerAccount.label }}</RouterLink
      >
    </template>
    <RiskProfileResultView
      v-if="shown"
      :result="shown.result"
      :question-version-changed="shown.questionVersionChanged"
      :unsaved="source === 'unsavedGuest'"
    >
      <template #candidates>
        <TestResultEtfCandidatesSection
          :type-name="typeName"
          :items="candidates.items.value"
          :is-pending="candidates.isPending.value"
          :is-error="candidates.isError.value"
          @retry="candidates.retry()"
          @select="selectCandidate"
        />
      </template>
    </RiskProfileResultView>
    <BaseErrorState
      v-else-if="accountFailure"
      class="mt-10"
      title="결과를 불러오지 못했어요"
      :message="getErrorMessage(accountFailure)"
      @retry="account.refetch()"
    />
    <div
      v-else-if="source === 'account' || auth.isFollowingSession"
      data-testid="result-loading"
      class="mt-10 grid gap-4"
    >
      <BaseSkeleton shape="block" class="h-10 w-2/3" />
      <BaseSkeleton shape="block" class="h-40" />
    </div>
  </RiskProfileQuestionScreen>
</template>
