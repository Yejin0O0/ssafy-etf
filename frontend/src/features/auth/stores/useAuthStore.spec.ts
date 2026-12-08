import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { ApiError } from '@/shared/api'
import { useAuthStore } from './useAuthStore'
import { refreshAccessToken } from '../api/authApi'
import { announceAuthSessionChange, onAuthSessionChange } from '../api/authSession'

vi.mock('../api/authApi')
vi.mock('../api/authSession')
beforeEach(() => {
  setActivePinia(createPinia())
  vi.resetAllMocks()
  vi.mocked(onAuthSessionChange).mockImplementation(() => vi.fn<() => void>())
})

describe('인증 저장소', () => {
  it('재발급한 Access 토큰을 저장하고 반환한다', async () => {
    vi.mocked(refreshAccessToken).mockResolvedValue({ accessToken: 'new' })
    const store = useAuthStore()
    const generation = store.generation
    await expect(store.refresh()).resolves.toBe('new')
    expect(store.accessToken).toBe('new')
    expect(store.generation).toBe(generation)
    expect(announceAuthSessionChange).not.toHaveBeenCalled()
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

  it.each(['logout', 'login'])(
    '재발급 중 %s으로 인증이 바뀌면 이전 토큰을 저장하지 않는다',
    async (transition) => {
      let finish!: (data: { accessToken: string }) => void
      vi.mocked(refreshAccessToken).mockImplementation(
        () =>
          new Promise((resolve) => {
            finish = resolve
          }),
      )
      const store = useAuthStore()
      store.setAccessToken('A')
      const request = store.refresh()
      const result = request.catch((error: unknown) => error)
      if (transition === 'logout') store.logout()
      else store.setAccessToken('B')
      finish({ accessToken: 'A의 새 토큰' })
      expect(await result).toMatchObject({ code: 'ERR_CANCELED' })
      expect(store.accessToken).toBe(transition === 'logout' ? null : 'B')
    },
  )

  it('다른 탭에서 인증을 바꾸면 메모리 토큰과 이전 재발급 결과를 폐기한다', async () => {
    let finish!: (data: { accessToken: string }) => void
    vi.mocked(refreshAccessToken).mockImplementation(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    const store = useAuthStore()
    store.setAccessToken('A')
    const generation = store.generation
    vi.mocked(announceAuthSessionChange).mockClear()
    const request = store.refresh()
    const result = request.catch((error: unknown) => error)
    vi.mocked(onAuthSessionChange).mock.calls.at(-1)![0]()
    finish({ accessToken: 'A의 새 토큰' })
    expect(await result).toMatchObject({ code: 'ERR_CANCELED' })
    expect(store.accessToken).toBeNull()
    expect(store.generation).toBe(generation + 1)
    expect(announceAuthSessionChange).not.toHaveBeenCalled()
  })
})
