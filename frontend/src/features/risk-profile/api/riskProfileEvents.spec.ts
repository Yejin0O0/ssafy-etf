import { afterEach, describe, expect, it, vi } from 'vitest'
import { http, NetworkError } from '@/shared/api'
import { recordRiskProfileEvent } from './riskProfileEvents'

afterEach(() => vi.restoreAllMocks())

describe('recordRiskProfileEvent (MVP-T11)', () => {
  it('지표 이벤트는 받은 본문을 인증과 독립적으로 보낸다', async () => {
    const post = vi.spyOn(http, 'post').mockResolvedValue({ status: 204 })

    await recordRiskProfileEvent({ eventType: 'share_view', channel: 'copy' })

    expect(post).toHaveBeenCalledWith(
      '/api/v1/risk-profiles/events',
      { eventType: 'share_view', channel: 'copy' },
      { authIndependent: true, skipAuthRefresh: true },
    )
  })

  it('기록에 실패해도 오류를 던지지 않는다', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    vi.spyOn(http, 'post').mockRejectedValue(new NetworkError('offline'))

    await expect(
      recordRiskProfileEvent({ eventType: 'result_reached', attemptId: 'a' }),
    ).resolves.toBeUndefined()
  })
})
