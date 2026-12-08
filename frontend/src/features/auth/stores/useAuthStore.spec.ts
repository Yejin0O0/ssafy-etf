import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { ApiError } from '@/shared/api'
import { useAuthStore } from './useAuthStore'
import { refreshAccessToken } from '../api/authApi'

vi.mock('../api/authApi')
beforeEach(() => {
  setActivePinia(createPinia())
  vi.resetAllMocks()
})

describe('인증 저장소', () => {
  it('재발급한 Access 토큰을 저장하고 반환한다', async () => {
    vi.mocked(refreshAccessToken).mockResolvedValue({ accessToken: 'new' })
    const store = useAuthStore()
    await expect(store.refresh()).resolves.toBe('new')
    expect(store.accessToken).toBe('new')
  })
  it('AUTH_REFRESH_RETRY면 한 번 더 재발급한다', async () => {
    vi.mocked(refreshAccessToken)
      .mockRejectedValueOnce(new ApiError(401, 'AUTH_REFRESH_RETRY', []))
      .mockResolvedValueOnce({ accessToken: 'new' })
    await expect(useAuthStore().refresh()).resolves.toBe('new')
    expect(refreshAccessToken).toHaveBeenCalledTimes(2)
  })
  it('다시 AUTH_REFRESH_RETRY를 받아도 더 반복하지 않는다', async () => {
    vi.mocked(refreshAccessToken).mockRejectedValue(new ApiError(401, 'AUTH_REFRESH_RETRY', []))
    await expect(useAuthStore().refresh()).rejects.toMatchObject({ code: 'AUTH_REFRESH_RETRY' })
    expect(refreshAccessToken).toHaveBeenCalledTimes(2)
  })
  it('다른 재발급 오류는 다시 요청하지 않는다', async () => {
    vi.mocked(refreshAccessToken).mockRejectedValue(new ApiError(401, 'AUTH_REFRESH_INVALID', []))
    await expect(useAuthStore().refresh()).rejects.toMatchObject({ code: 'AUTH_REFRESH_INVALID' })
    expect(refreshAccessToken).toHaveBeenCalledTimes(1)
  })
  it('로그아웃하면 메모리 토큰을 지운다', () => {
    const store = useAuthStore()
    store.setAccessToken('access')
    store.logout()
    expect(store.accessToken).toBeNull()
    expect(store.isLoggedIn).toBe(false)
  })
})
