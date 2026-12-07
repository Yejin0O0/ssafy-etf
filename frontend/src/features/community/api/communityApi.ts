import type { components } from '@/shared/api/schema'
import { apiPath, http } from '@/shared/api'

export type PostListResponse = components['schemas']['PostListResponse']
export type PostSummaryItem = components['schemas']['PostSummaryItem']

export const POST_LIST_SIZE = 10

export async function fetchPosts(page: number, size: number): Promise<PostListResponse> {
  const res = await http.get(apiPath('get', '/api/v1/posts'), { params: { page, size } })
  return res.data
}
