import { MISSING } from '@/shared/format'

import type { EtfDetailDistributions } from './types'

type Frequency = EtfDetailDistributions['frequency']

const FREQUENCY_LABEL: Record<NonNullable<Frequency>, string | null> = {
  MONTHLY: '월',
  QUARTERLY: '분기',
  SEMI_ANNUAL: '반기',
  ANNUAL: '연',
  NONE: '분배 없음',
  // 판단 불가는 주기 칸을 숨긴다 (MVP-D06)
  UNDETERMINED: null,
}

/** 정보 미확인(null)은 '분배 없음'(NONE)과 구분한다 (MVP-D06) */
export const FREQUENCY_UNKNOWN_LABEL = '정보 미확인'

/**
 * 분배 주기 화면 문구 (MVP-D06). 월·분기·반기·연은 그 이름, NONE은 '분배 없음', null은 '정보 미확인'이다.
 * 판단 불가(UNDETERMINED)는 칸을 숨기려고 null을 돌려준다. Record라서 명세에 코드가 늘면 type-check가 빠진 문구를 잡는다.
 */
export function distributionFrequencyLabel(frequency: Frequency): string | null {
  return frequency === null ? FREQUENCY_UNKNOWN_LABEL : FREQUENCY_LABEL[frequency]
}

const AMOUNT = new Intl.NumberFormat('ko-KR', { maximumFractionDigits: 2 })

/** 주당 분배금(원). 정수는 "1,200원", 소수가 있으면 "12.5원"처럼 소수를 살린다. 없으면 "-" */
export function formatDistributionAmount(amount: number | null): string {
  return amount === null ? MISSING : `${AMOUNT.format(amount)}원`
}
