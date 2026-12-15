import { apiPath, http } from '@/shared/api'
import type { InterestEtfList } from '../types'

/** 내 관심 ETF 목록 (MVP-W03). 최근 등록한 순, 상장폐지는 뒤 */
export async function fetchInterestEtfs(signal?: AbortSignal): Promise<InterestEtfList> {
  const { data } = await http.get<InterestEtfList>(
    apiPath('get', '/api/v1/members/me/interest-etfs'),
    { signal },
  )
  return data
}

/**
 * 관심 등록한다 (MVP-W01). 이미 담겨 있어도 성공한다. memberAuthGeneration은 화면이 회원으로 확인한 인증 세대로,
 * 보낼 때 로그인이 지워졌거나 세대가 바뀌었으면 보내지 않고 MemberAuthLostError를 던진다 (#194)
 */
export async function putInterestEtf(
  ticker: string,
  { memberAuthGeneration }: { memberAuthGeneration: number },
): Promise<void> {
  await http.put(apiPath('put', '/api/v1/members/me/interest-etfs/{ticker}', { ticker }), null, {
    memberAuthGeneration,
  })
}

/** 관심 등록을 해제한다 (MVP-W02). 담겨 있지 않아도 성공한다 */
export async function deleteInterestEtf(
  ticker: string,
  { memberAuthGeneration }: { memberAuthGeneration: number },
): Promise<void> {
  await http.delete(apiPath('delete', '/api/v1/members/me/interest-etfs/{ticker}', { ticker }), {
    memberAuthGeneration,
  })
}
