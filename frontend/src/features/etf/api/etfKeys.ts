import type { EtfListSort } from '../types'

export const etfKeys = {
  all: ['etf'] as const,
  lists: () => [...etfKeys.all, 'list'] as const,
  list: (sort: EtfListSort, size: number) => [...etfKeys.lists(), { sort, size }] as const,
}
