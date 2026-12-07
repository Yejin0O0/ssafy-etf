import type { components } from '@/shared/api/schema'
import { apiPath, http } from '@/shared/api'

export type PostListResponse = components['schemas']['PostListResponse']
export type PostSummaryItem = components['schemas']['PostSummaryItem']

export async function fetchPosts(page: number): Promise<PostListResponse> {
  const res = await http.get(apiPath('get', '/api/v1/posts'), { params: { page } })
  return res.data
}
