import { apiPath, http } from '@/shared/api'
import type { RiskProfileEventRequest } from '../types'

/**
 * 지표 이벤트를 남긴다 (MVP-T11). 기록이 실패해도 테스트·공유 흐름을 막지 않도록 오류를 던지지 않는다.
 * 부르는 쪽은 기다리지 않아도 된다
 */
export async function recordRiskProfileEvent(body: RiskProfileEventRequest): Promise<void> {
  try {
    await http.post(apiPath('post', '/api/v1/risk-profiles/events'), body, {
      authIndependent: true,
      skipAuthRefresh: true,
    })
  } catch (error) {
    console.error('지표 이벤트를 남기지 못했어요', error)
  }
}
