import { recordRiskProfileEvent } from './api/riskProfileEvents'

// 제출 직후 결과 페이지로 넘기는 시도 ID (MVP-T11 보충). 메모리에만 두고 한 번 쓰면 비워서,
// 새로고침·결과 다시 보기처럼 테스트 화면을 거치지 않고 연 결과 페이지는 결과 도달을 남기지 않는다
let pending: string | null = null

/** 테스트 화면이 결과 페이지로 가기 직전에 부른다 */
export function handOffResultReached(attemptId: string) {
  pending = attemptId
}

/** 결과 페이지가 결과를 그리면 부른다. 넘겨받은 시도가 있으면 결과 도달을 한 번 남긴다 */
export function reportResultReached() {
  const attemptId = pending
  pending = null
  if (attemptId) void recordRiskProfileEvent({ eventType: 'result_reached', attemptId })
}

/** 결과를 그리지 못했으면(이동 실패, 볼 결과 없음) 넘겨받은 시도를 버린다 */
export function dropResultReached() {
  pending = null
}
