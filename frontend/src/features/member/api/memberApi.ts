import { POST_LIST_SIZE } from '@/features/community'
import { apiPath, http } from '@/shared/api'
import type { components } from '@/shared/api/schema'

export type MemberPageResponse = components['schemas']['MemberPageResponse']
export type MemberPostsResponse = components['schemas']['PostListResponse']
export type FollowMemberListResponse = components['schemas']['FollowMemberListResponse']
/** 팔로워 목록인지 팔로잉 목록인지. API 경로의 마지막 부분과 같다 (MVP-C19) */
export type FollowListKind = 'followers' | 'following'

/** 팔로워·팔로잉 목록 한 페이지 크기 (API 규약 3절, MVP-C19) */
export const FOLLOW_LIST_SIZE = 20

export async function fetchMember(memberId: number): Promise<MemberPageResponse> {
  return (await http.get(apiPath('get', '/api/v1/members/{memberId}', { memberId }))).data
}

export async function fetchMemberPosts(
  memberId: number,
  page: number,
): Promise<MemberPostsResponse> {
  return (
    await http.get(apiPath('get', '/api/v1/members/{memberId}/posts', { memberId }), {
      params: { page, size: POST_LIST_SIZE },
    })
  ).data
}

export async function changeFollow(
  memberId: number,
  following: boolean,
): Promise<components['schemas']['FollowResponse']> {
  const path = apiPath('put', '/api/v1/members/{memberId}/follow', { memberId })
  return (following ? await http.put(path) : await http.delete(path)).data
}

export async function fetchFollowList(
  memberId: number,
  kind: FollowListKind,
  page: number,
): Promise<FollowMemberListResponse> {
  const path =
    kind === 'followers'
      ? apiPath('get', '/api/v1/members/{memberId}/followers', { memberId })
      : apiPath('get', '/api/v1/members/{memberId}/following', { memberId })
  return (await http.get(path, { params: { page, size: FOLLOW_LIST_SIZE } })).data
}
