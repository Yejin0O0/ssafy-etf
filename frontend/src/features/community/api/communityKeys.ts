export const communityKeys = {
  all: ['community'] as const,
  lists: () => [...communityKeys.all, 'list'] as const,
  list: (page: number, size: number) => [...communityKeys.lists(), { page, size }] as const,
}
