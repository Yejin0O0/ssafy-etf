import type { QueryClient } from '@tanstack/vue-query'

/**
 * 앱(조회 캐시)마다 관심 목록 요청을 실제로 보낸 횟수. 조회 함수가 요청을 시작할 때 올린다.
 * 하트는 요청 성공 뒤에 시작한 조회의 목록만 서버 상태로 믿는다(그 전에 시작한 조회의 늦은 응답이 하트를 덮지 않게).
 * 화면 구독이 아니라 요청 시작을 세므로, 화면을 다시 열 때 시작된 조회도 빠지지 않고 이미 나가 있던 조회를 두 번 세지 않는다
 */
const seqs = new WeakMap<QueryClient, number>()

export function noteListFetchStart(client: QueryClient) {
  seqs.set(client, listFetchSeq(client) + 1)
}

export function listFetchSeq(client: QueryClient): number {
  return seqs.get(client) ?? 0
}
