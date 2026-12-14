export const communityKeys = {
  all: ['community'] as const,
  lists: () => [...communityKeys.all, 'list'] as const,
  list: (page: number, size: number) => [...communityKeys.lists(), { page, size }] as const,
  following: (page: number, size: number) =>
    [...communityKeys.lists(), 'following', { page, size }] as const,
  details: () => [...communityKeys.all, 'detail'] as const,
  detail: (id: number) => [...communityKeys.details(), id] as const,
  comments: (postId: number) => [...communityKeys.detail(postId), 'comments'] as const,
  confirmedComments: (postId: number) =>
    [...communityKeys.detail(postId), 'confirmed-comments'] as const,
}
