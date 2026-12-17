<script setup lang="ts">
import { computed, onUnmounted, watch } from 'vue'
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

const codes = computed(() => parseCompareCodes(route.query.codes).codes)
// 최대 2개라 열 자리마다 상세 조회를 하나씩 둔다. 앞 열을 빼면 뒤 ETF가 앞 자리로 와도 같은 캐시를 쓴다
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

// 토스트는 주소가 바깥에서 들어올 때마다 처음 버릴 때 한 번만 띄운다.
// 형식 오류를 버린 뒤 없는 코드(404)를 또 버려도 같은 주소의 정리라 한 번이다
let notified = false
function notifyDropped() {
  if (notified) return
  notified = true
  toast.show(DROPPED_MESSAGE)
}

// 주소 정리: 형식 오류·중복은 버리고 토스트, 3개 이상은 앞의 2개만 남긴다 (CMP-01 보충)
watch(
  () => route.query.codes,
  (raw) => {
    if (raw !== replacedCodes) notified = false
    const parsed = parseCompareCodes(raw)
    const cleaned = parsed.codes.length ? parsed.codes.join(',') : undefined
    if (raw === cleaned) return
    if (parsed.dropped) notifyDropped()
    replaceCodes(parsed.codes)
  },
  { immediate: true },
)

const isNotFound = (i: number) => {
  const error = queries[i]?.error.value
  return error instanceof ApiError && error.code === 'ETF_NOT_FOUND'
}
// 없는 코드는 상세 조회가 404여야 알 수 있다. 그 코드를 빼고 주소를 정리한다
const notFoundCodes = computed(() => codes.value.filter((_, i) => isNotFound(i)))
watch(
  notFoundCodes,
  (missing) => {
    if (missing.length === 0 || isLeaving) return
    notifyDropped()
    replaceCodes(codes.value.filter((code) => !missing.includes(code)))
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
