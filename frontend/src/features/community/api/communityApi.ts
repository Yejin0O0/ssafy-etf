import type { components } from '@/shared/api/schema'
import { apiPath, http } from '@/shared/api'

export type PostListResponse = components['schemas']['PostListResponse']
export type PostSummaryItem = components['schemas']['PostSummaryItem']
export type PostDetailItem = components['schemas']['PostDetailItem']
export type FollowingPostListResponse = components['schemas']['FollowingPostListResponse']
export type CommentListResponse = components['schemas']['CommentListResponse']
export type CommentItem = components['schemas']['CommentItem']
export type PostCreateRequest = components['schemas']['PostCreateRequest']
export type PostUpdateRequest = components['schemas']['PostUpdateRequest']

export const POST_LIST_SIZE = 10

export async function fetchPosts(page: number, size: number): Promise<PostListResponse> {
  const res = await http.get(apiPath('get', '/api/v1/posts'), { params: { page, size } })
  return res.data
}

export async function fetchFollowingPosts(
  page: number,
  size: number,
): Promise<FollowingPostListResponse> {
  const res = await http.get(apiPath('get', '/api/v1/posts/following'), { params: { page, size } })
  return res.data
}

export async function fetchPost(postId: number): Promise<PostDetailItem> {
  const res = await http.get(apiPath('get', '/api/v1/posts/{postId}', { postId }))
  return res.data
}

export async function fetchComments(postId: number): Promise<CommentListResponse> {
  const res = await http.get(apiPath('get', '/api/v1/posts/{postId}/comments', { postId }))
  return res.data
}

export async function createPost(body: PostCreateRequest): Promise<PostDetailItem> {
  const res = await http.post(apiPath('post', '/api/v1/posts'), body)
  return res.data
}

export async function updatePost(postId: number, body: PostUpdateRequest): Promise<PostDetailItem> {
  const res = await http.patch(apiPath('patch', '/api/v1/posts/{postId}', { postId }), body)
  return res.data
}
