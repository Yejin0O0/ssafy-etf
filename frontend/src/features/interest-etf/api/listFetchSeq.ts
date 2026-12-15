import type { QueryClient } from '@tanstack/vue-query'

/**
 * 앱(조회 캐시)마다 관심 목록 요청을 실제로 보낸 횟수. 조회 함수가 요청을 시작할 때 올린다.
 * 하트는 요청 성공 뒤에 시작한 조회의 목록만 서버 상태로 믿는다(그 전에 시작한 조회의 늦은 응답이 하트를 덮지 않게).
 * 화면 구독이 아니라 요청 시작을 세므로, 화면을 다시 열 때 시작된 조회도 빠지지 않고 이미 나가 있던 조회를 두 번 세지 않는다
 */
const seqs = new WeakMap<QueryClient, number>()

/** 받은 목록 응답마다 그 요청을 시작한 번호. 캐시에 들어간 목록이 언제 시작한 조회의 것인지 알 수 있다 */
const responseSeqs = new WeakMap<object, number>()

/** 요청 시작을 세고, 이 요청의 번호를 돌려준다 */
export function noteListFetchStart(client: QueryClient): number {
  const seq = listFetchSeq(client) + 1
  seqs.set(client, seq)
  return seq
}

export function listFetchSeq(client: QueryClient): number {
  return seqs.get(client) ?? 0
}

/** 받은 목록에 그 요청의 시작 번호를 붙인다 */
export function noteListResponse(list: object, seq: number) {
  responseSeqs.set(list, seq)
}

/** 이 목록을 받은 요청의 시작 번호. 조회 응답이 아닌 목록(화면이 고쳐 넣은 캐시 등)이면 undefined다 */
export function listResponseSeq(list: object): number | undefined {
  return responseSeqs.get(list)
}
