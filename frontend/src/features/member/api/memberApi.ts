import { POST_LIST_SIZE } from '@/features/community'
import { apiPath, http } from '@/shared/api'
import type { components } from '@/shared/api/schema'

export type MemberPageResponse = components['schemas']['MemberPageResponse']
export type MemberPostsResponse = components['schemas']['PostListResponse']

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
