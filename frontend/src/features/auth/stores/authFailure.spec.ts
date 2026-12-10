import { afterEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { configureAuth, http, NetworkError } from '@/shared/api'
import { useAuthStore } from './useAuthStore'
import { isAuthSessionRestoreBlocked, markAuthSessionChanged } from '../api/authSession'

const adapter = http.defaults.adapter
afterEach(() => {
  configureAuth(null)
  http.defaults.adapter = adapter
  vi.unstubAllGlobals()
})

it('보호된 요청의 재발급 네트워크 실패는 다른 탭과 새로고침의 복원을 막지 않는다', async () => {
  const storage = new Map<string, string>()
  vi.stubGlobal('localStorage', {
    getItem: (key: string) => storage.get(key) ?? null,
    setItem: (key: string, value: string) => storage.set(key, value),
  })
  vi.stubGlobal('BroadcastChannel', undefined)
  markAuthSessionChanged()
  setActivePinia(createPinia())
  const first = useAuthStore()
  first.setAccessToken('expired-access')
  const second = useAuthStore(createPinia())
  second.setAccessToken('other-tab-access')
  configureAuth({
    getAccessToken: () => first.accessToken,
    getGeneration: () => first.generation,
    refresh: () => first.refresh(),
    onAuthFailure: () => first.clearAfterAuthFailure(),
  })
  http.defaults.adapter = async (config) => {
    if (config.url === '/api/v1/auth/refresh') throw new NetworkError('offline')
    throw { config, response: { status: 401, data: { code: 'AUTH_TOKEN_EXPIRED' } } }
  }
  await expect(http.get('/api/v1/members/me')).rejects.toBeInstanceOf(NetworkError)
  expect(first.isLoggedIn).toBe(false)
  expect(second.isLoggedIn).toBe(true)
  expect(isAuthSessionRestoreBlocked()).toBe(false)
  http.defaults.adapter = async (config) => ({
    config,
    status: 200,
    statusText: 'OK',
    headers: {},
    data: { accessToken: 'restored-access' },
  })
  setActivePinia(createPinia())
  const reloaded = useAuthStore()
  await reloaded.restore()
  expect(reloaded.accessToken).toBe('restored-access')
  first.$dispose()
  second.$dispose()
  reloaded.$dispose()
})
