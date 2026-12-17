<script setup lang="ts">
import { computed, onUnmounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'

import { ApiError } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import AppLayout from '@/shared/components/AppLayout.vue'
import BaseEmptyState from '@/shared/components/BaseEmptyState.vue'
import { useEtfDetail } from '@/features/etf'
import {
  COMPARE_MAX,
  CompareSearchBox,
  CompareTable,
  addCompareCode,
  parseCompareCodes,
  pickCompareCodes,
  removeCompareCode,
  type CompareColumn,
} from '@/features/compare'

/**
 * ETF 비교 (CMP-01·02). 담긴 ETF의 원본은 주소 `?codes=` 하나다. 스토어·브라우저 저장소에 따로 두지 않는다.
 * 열마다 ETF 상세 조회를 그대로 쓴다(비교 전용 API는 없다). 상세에서 넘어오면 그 캐시를 그대로 쓴다.
 * 담기·빼기·주소 정리는 모두 `replace`라 뒤로가기 기록을 쌓지 않는다.
 */
const route = useRoute()
const router = useRouter()
const toast = useToast()

const DROPPED_MESSAGE = '찾을 수 없는 ETF는 뺐어요'

const parsed = computed(() => parseCompareCodes(route.query.codes))
/** 상세 조회가 404라 없다고 확인된 코드. 주소가 바깥에서 새로 들어오면 비운다 */
const missingCodes = ref<string[]>([])
const isMissing = (code: string) => missingCodes.value.includes(code)
// 형식 오류·중복·없는 코드를 모두 버린 뒤 앞의 2개다. 앞 열이 없는 코드면 다음 코드가 그 자리로 온다
const codes = computed(() => pickCompareCodes(parsed.value.codes, missingCodes.value))
// 최대 2개라 열 자리마다 상세 조회를 하나씩 둔다. 앞 열을 빼면 뒤 ETF가 앞 자리로 와도 같은 캐시를 쓴다.
// 그래서 조회는 보이는 2개만 하고, 3번째 코드부터는 앞 열이 없는 코드일 때만 차례로 조회한다
const queries = [
  useEtfDetail(() => codes.value[0] ?? ''),
  useEtfDetail(() => codes.value[1] ?? ''),
] as const

/** 이 화면이 마지막으로 바꾼 codes. 주소가 이 값과 다르면 바깥(주소 입력·링크)에서 새로 들어온 것이다 */
let replacedCodes: string | undefined

// 다른 화면(예: 상세 보기)으로 떠나는 중에는 주소를 고치지 않는다. 늦게 온 404 정리가 그 이동을 끊지 않게 한다.
// 이동이 막히거나 취소되면 비교 화면에 남으므로 다시 고칠 수 있게 푼다
let isLeaving = false
onBeforeRouteLeave(() => {
  isLeaving = true
})
onUnmounted(
  router.afterEach((_to, _from, failure) => {
    if (failure) isLeaving = false
  }),
)

function replaceCodes(next: readonly string[]) {
  if (isLeaving) return
  replacedCodes = next.length ? next.join(',') : undefined
  router.replace({ query: { ...route.query, codes: replacedCodes } })
}

// 토스트는 주소가 바깥에서 들어올 때마다 처음 버릴 때 한 번만 띄운다
let notified = false
function notifyDropped() {
  if (notified) return
  notified = true
  toast.show(DROPPED_MESSAGE)
}

// 주소가 바깥에서 새로 들어오면 그 주소의 정리를 처음부터 한다.
// sync라 새 주소에서 담긴 ETF를 고르기 전에 지난 주소에서 찾은 없는 코드를 비운다
watch(
  () => route.query.codes,
  (raw) => {
    if (raw === replacedCodes) return
    notified = false
    missingCodes.value = []
  },
  { flush: 'sync' },
)

const isNotFound = (i: number) => {
  const error = queries[i]?.error.value
  return error instanceof ApiError && error.code === 'ETF_NOT_FOUND'
}
/** 있는 ETF로 확인됐다. 404가 아닌 오류는 없는 코드인지 알 수 없어 열을 두고 다시 시도하게 한다 */
const isConfirmed = (i: number) =>
  queries[i]?.data.value !== undefined || (queries[i]?.isError.value === true && !isNotFound(i))

// 없는 코드는 상세 조회가 404여야 알 수 있다. 그 코드를 빼면 다음 코드가 그 자리로 와서 조회된다
watch(
  () => codes.value.filter((_, i) => isNotFound(i)),
  (missing) => {
    if (missing.length === 0 || isLeaving) return
    missingCodes.value = [...missingCodes.value, ...missing]
  },
  { immediate: true },
)

/**
 * 주소를 정리할 codes. 아직 정할 수 없으면 null이다.
 * 주소에 뒤 코드가 남았으면 보이는 열이 모두 있는 ETF로 확인될 때까지 기다린다. 미리 2개로 자르면 그 뒤 없는 코드를 뺄 때 다음 코드를 잃는다.
 */
const settledCodes = computed<string[] | null>(() => {
  const shown = codes.value
  if (shown.some((_, i) => isNotFound(i))) return null
  const hasNext = parsed.value.codes.some((code) => !shown.includes(code) && !isMissing(code))
  if (hasNext && !shown.every((_, i) => isConfirmed(i))) return null
  return shown
})

// 주소 정리: 형식 오류·중복·없는 코드를 버린 뒤 앞의 2개로 한 번에 replace한다 (CMP-01 보충).
// 버린 것이 있으면 토스트를 띄우고, 3개 이상이라 뒤만 자른 것은 띄우지 않는다
watch(
  [() => route.query.codes, settledCodes],
  ([raw, next]) => {
    if (next === null || isLeaving) return
    const cleaned = next.length ? next.join(',') : undefined
    if (raw === cleaned) return
    if (parsed.value.dropped || parsed.value.codes.some(isMissing)) notifyDropped()
    replaceCodes(next)
  },
  { immediate: true },
)

const columns = computed<CompareColumn[]>(() =>
  codes.value.flatMap((ticker, i) => {
    if (isNotFound(i)) return []
    const query = queries[i]!
    const etf = query.data.value ?? null
    const status = etf ? 'ready' : query.isError.value ? 'error' : 'pending'
    return [{ ticker, etf, status }]
  }),
)

const isFull = computed(() => codes.value.length >= COMPARE_MAX)

function add(code: string) {
  const next = addCompareCode(codes.value, code)
  if (next.length !== codes.value.length) replaceCodes(next)
}

function remove(code: string) {
  replaceCodes(removeCompareCode(codes.value, code))
}

function retry(code: string) {
  queries[codes.value.indexOf(code)]?.refetch()
}
</script>

<template>
  <AppLayout tone="page">
    <div class="grid gap-4 py-4">
      <h1 class="text-20 font-black tracking-tighter text-ink desktop:text-24">ETF 비교</h1>

      <div class="grid gap-1.5 desktop:max-w-md">
        <CompareSearchBox :codes="codes" :disabled="isFull" @add="add" />
        <p v-if="isFull" data-testid="compare-full" class="text-13 text-ink-mute">
          한 번에 2개까지 비교할 수 있어요. 하나를 빼 주세요
        </p>
      </div>

      <BaseEmptyState
        v-if="columns.length === 0"
        title="비교할 ETF 2개를 골라 주세요"
        description="검색해서 담으면 비용·규모·위험·수익률을 나란히 볼 수 있어요"
      />
      <CompareTable v-else :columns="columns" @remove="remove" @retry="retry" />
    </div>
  </AppLayout>
</template>
