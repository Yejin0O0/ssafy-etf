export const etfKeys = {
  all: ['etf'] as const,
  lists: () => [...etfKeys.all, 'list'] as const,
  list: (sort: string, size: number) => [...etfKeys.lists(), { sort, size }] as const,
}
