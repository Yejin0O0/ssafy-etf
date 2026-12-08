import { useMutation } from '@tanstack/vue-query'

import { ApiError } from '@/shared/api'
import { useAuthStore } from '../stores/useAuthStore'
import { login, type LoginRequest } from './authApi'

export function useLogin() {
  const authStore = useAuthStore()
  return useMutation({
    mutationFn: async (request: LoginRequest) => {
      const data = await login(request)
      if (!data.accessToken) throw new ApiError(502, 'UNKNOWN', [])
      return data.accessToken
    },
    onSuccess: (token) => authStore.setAccessToken(token),
  })
}
