import { apiPath, http } from '@/shared/api'
import type { EtfRatingChoice, EtfRatingResult } from '../types'

/** ETF 평가 결과 (MVP-D09). 로그인했으면 인터셉터가 토큰을 실어 내 평가도 받는다 */
export async function fetchEtfRating(
  ticker: string,
  signal?: AbortSignal,
): Promise<EtfRatingResult> {
  const { data } = await http.get<EtfRatingResult>(
    apiPath('get', '/api/v1/etfs/{ticker}/rating', { ticker }),
    { signal },
  )
  return data
}

/**
 * 원하는 최종 상태로 맞춘다 (MVP-D08). 같은 요청을 다시 보내도 결과가 같고 응답은 조회와 같다.
 * 좋아요·별로예요는 보유 확인을 함께 보낸다. memberAuthGeneration은 화면이 회원으로 확인한 인증 세대로,
 * 보낼 때 로그인이 지워졌거나 세대가 바뀌었으면 보내지 않고 MemberAuthLostError를 던진다 (#194)
 */
export async function putEtfRating(
  ticker: string,
  choice: EtfRatingChoice,
  { memberAuthGeneration }: { memberAuthGeneration: number },
): Promise<EtfRatingResult> {
  const body = choice === 'NONE' ? { rating: choice } : { rating: choice, holdingConfirmed: true }
  const { data } = await http.put<EtfRatingResult>(
    apiPath('put', '/api/v1/etfs/{ticker}/rating', { ticker }),
    body,
    { memberAuthGeneration },
  )
  return data
}
