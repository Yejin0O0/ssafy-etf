import type { RiskProfileResult } from './types'

// 회원이 방금 받은 결과를 결과 페이지로 넘긴다. sessionStorage에 두면 로그인 뒤 저장 선택(MVP-T12)이
// 비회원 결과로 보므로 메모리에만 둔다. 새로고침하면 사라지고, 다시 보기는 계정 결과를 읽는다(MVP-T06).
// 받은 때의 로그인 세대(auth generation)를 함께 두고, 로그아웃·다른 계정 로그인으로 세대가 바뀌면 읽지 않는다
let latest: { result: RiskProfileResult; generation: number } | null = null

export function rememberMemberResult(result: RiskProfileResult, generation: number) {
  latest = { result, generation }
}

export function readMemberResult(generation: number): RiskProfileResult | null {
  return latest?.generation === generation ? latest.result : null
}

export function clearMemberResult() {
  latest = null
}
