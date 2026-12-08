import { computed } from 'vue'
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { apiPath, createAuthCanceledError, http } from '@/shared/api'
import type { components } from '@/shared/api/schema'
import { useAuthStore } from '../stores/useAuthStore'

export function useMyInfo() {
  const auth = useAuthStore()
  return useQuery({
    queryKey: computed(() => ['my-info', auth.generation]),
    enabled: computed(() => auth.isLoggedIn),
    queryFn: async ({ signal }) => {
      const { data } = await http.get<components['schemas']['MyInfoResponse']>(
        apiPath('get', '/api/v1/members/me'),
        { signal },
      )
      return data
    },
  })
}

export function useWithdrawal(onWithdrawn: () => void) {
  const auth = useAuthStore()
  const queries = useQueryClient()
  return useMutation({
    mutationFn: async (request: components['schemas']['WithdrawalRequest']) => {
      const generation = auth.generation
      await http.delete(apiPath('delete', '/api/v1/members/me'), { data: request })
      if (generation !== auth.generation) throw createAuthCanceledError()
      onWithdrawn()
      auth.logout()
      await queries.cancelQueries()
      queries.clear()
    },
    retry: false,
  })
}
