import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { ApiError } from '@/shared/api'
import { useAuthStore } from './useAuthStore'
import { refreshAccessToken } from '../api/authApi'
import {
  announceAuthSessionChange,
  announceAuthSessionLogout,
  getAuthSessionKey,
  getAuthSessionRevision,
  onAuthSessionChange,
} from '../api/authSession'
import { NetworkError } from '@/shared/api'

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
    const finishes: ((data: { accessToken: string }) => void)[] = []
    vi.mocked(refreshAccessToken).mockImplementation(
      () =>
        new Promise((resolve) => {
          finishes.push(resolve)
        }),
    )
    const store = useAuthStore()
    store.setAccessToken('A')
    const generation = store.generation
    vi.mocked(announceAuthSessionChange).mockClear()
    const request = store.refresh()
    const result = request.catch((error: unknown) => error)
    vi.mocked(onAuthSessionChange).mock.calls.at(-1)![0]()
    // 알림 뒤 새 로그인을 따르는 재발급(finishes[1])은 아직 끝나지 않았다
    finishes[0]!({ accessToken: 'A의 새 토큰' })
    expect(await result).toMatchObject({ code: 'ERR_CANCELED' })
    expect(store.accessToken).toBeNull()
    expect(store.generation).toBe(generation + 1)
    expect(announceAuthSessionChange).not.toHaveBeenCalled()
  })
})

// 회원 ID(sub)만 담은 Access 토큰 모양. 서명은 FE가 확인하지 않는다
function accessFor(memberId: number) {
  const payload = btoa(JSON.stringify({ sub: String(memberId) })).replace(/=+$/, '')
  return `header.${payload}.signature`
}
function receiveSessionChange(loggedOutSession?: string) {
  vi.mocked(onAuthSessionChange).mock.calls.at(-1)![0](loggedOutSession)
}

describe('앱 시작 로그인 복원 (MVP-A02, 인증 설계 04 공통 3)', () => {
  it('Refresh 쿠키가 유효하면 재발급을 한 번 불러 로그인 상태가 된다', async () => {
    vi.mocked(refreshAccessToken).mockResolvedValue({ accessToken: 'restored' })
    const store = useAuthStore()
    await store.restore()
    expect(refreshAccessToken).toHaveBeenCalledTimes(1)
    expect(store.accessToken).toBe('restored')
    expect(store.isLoggedIn).toBe(true)
  })

  it.each([
    ['쿠키 없음', new ApiError(401, 'AUTH_REFRESH_INVALID', [])],
    ['네트워크 오류', new NetworkError('offline')],
  ])('재발급이 실패(%s)하면 오류 없이 비로그인으로 시작한다', async (_, error) => {
    vi.mocked(refreshAccessToken).mockRejectedValue(error)
    const store = useAuthStore()
    await expect(store.restore()).resolves.toBeUndefined()
    expect(store.isLoggedIn).toBe(false)
    // 다른 탭의 로그인은 건드리지 않는다
    expect(announceAuthSessionLogout).not.toHaveBeenCalled()
  })

  it('복원이 끝나야 whenRestored가 끝난다', async () => {
    let finish!: (data: { accessToken: string }) => void
    vi.mocked(refreshAccessToken).mockImplementation(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    const store = useAuthStore()
    void store.restore()
    let restored = false
    void store.whenRestored().then(() => {
      restored = true
    })
    await Promise.resolve()
    expect(restored).toBe(false)
    finish({ accessToken: 'restored' })
    await store.whenRestored()
    expect(restored).toBe(true)
    expect(store.isLoggedIn).toBe(true)
  })

  it('복원을 기다리기 시작한 뒤 알림이 와도 후속 재발급까지 기다린다', async () => {
    const finishes: ((data: { accessToken: string }) => void)[] = []
    vi.mocked(refreshAccessToken).mockImplementation(
      () => new Promise((resolve) => finishes.push(resolve)),
    )
    const store = useAuthStore()
    void store.restore()
    let completed = false
    const waiting = store.whenRestored().then(() => {
      completed = true
    })
    receiveSessionChange()
    finishes[0]!({ accessToken: 'old' })
    await new Promise((resolve) => setTimeout(resolve))
    expect(completed).toBe(false)
    finishes[1]!({ accessToken: 'new' })
    await waiting
    expect(store.accessToken).toBe('new')
  })

  it('복원 중에 다른 탭 알림이 오면 그 재발급까지 기다린다', async () => {
    const finishes: ((data: { accessToken: string }) => void)[] = []
    vi.mocked(refreshAccessToken).mockImplementation(
      () =>
        new Promise((resolve) => {
          finishes.push(resolve)
        }),
    )
    const store = useAuthStore()
    void store.restore()
    receiveSessionChange()
    finishes[0]!({ accessToken: 'canceled' })
    let restored = false
    void store.whenRestored().then(() => {
      restored = true
    })
    await new Promise((resolve) => setTimeout(resolve))
    expect(restored).toBe(false)
    finishes[1]!({ accessToken: 'followed' })
    await store.whenRestored()
    expect(store.accessToken).toBe('followed')
  })

  it('예상하지 못한 오류만 남기고 비로그인으로 시작한다', async () => {
    const log = vi.spyOn(console, 'error').mockImplementation(() => {})
    vi.mocked(refreshAccessToken).mockRejectedValue(new TypeError('bug'))
    const store = useAuthStore()
    await store.restore()
    expect(store.isLoggedIn).toBe(false)
    expect(log).toHaveBeenCalledTimes(1)
    log.mockRestore()
  })

  it('복원을 시작하지 않았으면 whenRestored는 바로 끝난다', async () => {
    await expect(useAuthStore().whenRestored()).resolves.toBeUndefined()
    expect(refreshAccessToken).not.toHaveBeenCalled()
  })
})

describe('다른 탭의 인증 변경 따라가기 (MVP-A02)', () => {
  it('같은 계정으로 다시 로그인하면 재발급으로 새 Access를 받아 로그인 상태를 유지한다', async () => {
    const store = useAuthStore()
    store.setAccessToken(accessFor(1))
    const switched = vi.fn<() => void>()
    store.onAccountSwitch(switched)
    vi.mocked(refreshAccessToken).mockResolvedValue({ accessToken: accessFor(1) + 'new' })
    const generation = store.generation
    receiveSessionChange()
    // 알림 전에 시작한 요청 결과를 버리도록 세대부터 올린다
    expect(store.generation).toBe(generation + 1)
    await vi.waitFor(() => expect(store.isLoggedIn).toBe(true))
    expect(refreshAccessToken).toHaveBeenCalledTimes(1)
    expect(store.accessToken).toBe(accessFor(1) + 'new')
    expect(switched).not.toHaveBeenCalled()
  })

  it('같은 계정의 Access를 재발급하면 인증 세대를 유지하고 계정 전환을 알리지 않는다 (#58)', async () => {
    const store = useAuthStore()
    store.setAccessToken(accessFor(1))
    const switched = vi.fn<() => void>()
    store.onAccountSwitch(switched)
    vi.mocked(refreshAccessToken).mockResolvedValue({ accessToken: accessFor(1) + 'new' })
    const generation = store.generation
    await expect(store.refresh()).resolves.toBe(accessFor(1) + 'new')
    expect(store.generation).toBe(generation)
    expect(switched).not.toHaveBeenCalled()
  })

  it('알림 전에 재발급으로 다른 계정의 Access를 받으면 인증 세대를 한 번 올리고 계정 전환을 알린다 (#58)', async () => {
    const store = useAuthStore()
    store.setAccessToken(accessFor(1))
    const switched = vi.fn<() => void>()
    store.onAccountSwitch(switched)
    vi.mocked(refreshAccessToken).mockResolvedValue({ accessToken: accessFor(2) })
    const generation = store.generation
    await store.refresh()
    // 이전 계정에서 시작한 요청의 결과와 조회 캐시를 버리도록 세대를 바꾼다
    expect(store.generation).toBe(generation + 1)
    expect(store.accessToken).toBe(accessFor(2))
    expect(switched).toHaveBeenCalledTimes(1)
  })

  it('세션 표식도 바뀐 다른 계정 재발급은 인증 세대를 한 번만 올린다 (#58)', async () => {
    vi.mocked(getAuthSessionRevision).mockReturnValue('before')
    const store = useAuthStore()
    store.setAccessToken(accessFor(1))
    vi.mocked(getAuthSessionRevision).mockReturnValue('after')
    vi.mocked(refreshAccessToken).mockImplementation(async (onRevision) => {
      onRevision?.('after')
      return { accessToken: accessFor(2) }
    })
    const generation = store.generation
    await store.refresh()
    expect(store.generation).toBe(generation + 1)
  })

  it('다른 탭 알림보다 일반 재발급이 먼저 끝나도 계정 전환을 한 번 알린다', async () => {
    const store = useAuthStore()
    store.setAccessToken(accessFor(1))
    const switched = vi.fn<() => void>()
    store.onAccountSwitch(switched)
    vi.mocked(refreshAccessToken).mockResolvedValue({ accessToken: accessFor(2) })
    await store.refresh()
    expect(switched).toHaveBeenCalledTimes(1)
    receiveSessionChange()
    await vi.waitFor(() => expect(refreshAccessToken).toHaveBeenCalledTimes(2))
    await vi.waitFor(() => expect(store.isLoggedIn).toBe(true))
    expect(switched).toHaveBeenCalledTimes(1)
  })

  it('동기화가 실패해도 마지막 회원을 기억해 후속 계정 전환을 알린다', async () => {
    const store = useAuthStore()
    store.setAccessToken(accessFor(1))
    const switched = vi.fn<() => void>()
    store.onAccountSwitch(switched)
    vi.mocked(refreshAccessToken).mockRejectedValueOnce(new NetworkError('offline'))
    receiveSessionChange()
    await vi.waitFor(() => expect(refreshAccessToken).toHaveBeenCalledTimes(1))
    await new Promise((resolve) => setTimeout(resolve))
    vi.mocked(refreshAccessToken).mockResolvedValue({ accessToken: accessFor(2) })
    receiveSessionChange()
    await vi.waitFor(() => expect(store.isLoggedIn).toBe(true))
    expect(switched).toHaveBeenCalledTimes(1)
  })

  it('다른 계정으로 로그인하면 계정 전환을 알린다', async () => {
    const store = useAuthStore()
    store.setAccessToken(accessFor(1))
    const switched = vi.fn<() => void>()
    store.onAccountSwitch(switched)
    vi.mocked(refreshAccessToken).mockResolvedValue({ accessToken: accessFor(2) })
    receiveSessionChange()
    await vi.waitFor(() => expect(switched).toHaveBeenCalledTimes(1))
    expect(store.accessToken).toBe(accessFor(2))
  })

  it('비로그인 탭은 다른 탭의 로그인을 따라 로그인하고 계정 전환으로 보지 않는다', async () => {
    const store = useAuthStore()
    const switched = vi.fn<() => void>()
    store.onAccountSwitch(switched)
    vi.mocked(refreshAccessToken).mockResolvedValue({ accessToken: accessFor(2) })
    receiveSessionChange()
    await vi.waitFor(() => expect(store.isLoggedIn).toBe(true))
    expect(switched).not.toHaveBeenCalled()
  })

  it('다른 탭에서 로그아웃하면 재발급이 AUTH_REFRESH_INVALID로 실패해 비로그인이 된다', async () => {
    vi.mocked(getAuthSessionKey).mockReturnValue('login-1')
    const store = useAuthStore()
    store.setAccessToken(accessFor(1))
    vi.mocked(refreshAccessToken).mockRejectedValue(new ApiError(401, 'AUTH_REFRESH_INVALID', []))
    receiveSessionChange('login-1')
    expect(store.isLoggedIn).toBe(false)
    await vi.waitFor(() => expect(refreshAccessToken).toHaveBeenCalledTimes(1))
    await Promise.resolve()
    expect(store.isLoggedIn).toBe(false)
    // 받은 탭이 다시 로그아웃 알림을 보내 다른 탭의 새 로그인을 지우지 않는다
    expect(announceAuthSessionLogout).not.toHaveBeenCalled()
  })

  it.each([false, true])(
    '원격 로그아웃 뒤 B 로그인도 이전 A와 비교한다 (로그아웃 선반영: %s)',
    async (logoutFirst) => {
      vi.mocked(getAuthSessionKey).mockReturnValue('A')
      vi.mocked(getAuthSessionRevision).mockReturnValue('A')
      const store = useAuthStore()
      store.setAccessToken(accessFor(1))
      const switched = vi.fn<() => void>()
      store.onAccountSwitch(switched)
      if (logoutFirst) {
        vi.mocked(refreshAccessToken).mockRejectedValueOnce(
          new ApiError(401, 'AUTH_REFRESH_INVALID', []),
        )
        receiveSessionChange('A')
        await new Promise((resolve) => setTimeout(resolve))
      }
      vi.mocked(getAuthSessionRevision).mockReturnValue('B')
      vi.mocked(refreshAccessToken).mockImplementation(async (publish) => {
        publish?.('B')
        return { accessToken: accessFor(2) }
      })
      receiveSessionChange(logoutFirst ? undefined : 'A')
      await vi.waitFor(() => expect(store.isLoggedIn).toBe(true))
      expect(switched).toHaveBeenCalledTimes(1)
    },
  )

  it('알림이 이어서 오면 이전 재발급 결과는 버리고 처음 계정과 비교한다', async () => {
    const finishes: ((data: { accessToken: string }) => void)[] = []
    vi.mocked(refreshAccessToken).mockImplementation(
      () =>
        new Promise((resolve) => {
          finishes.push(resolve)
        }),
    )
    const store = useAuthStore()
    store.setAccessToken(accessFor(1))
    const switched = vi.fn<() => void>()
    store.onAccountSwitch(switched)
    receiveSessionChange()
    await vi.waitFor(() => expect(finishes).toHaveLength(1))
    receiveSessionChange()
    await vi.waitFor(() => expect(finishes).toHaveLength(2))
    finishes[0]!({ accessToken: accessFor(3) })
    finishes[1]!({ accessToken: accessFor(2) })
    await vi.waitFor(() => expect(switched).toHaveBeenCalledTimes(1))
    expect(store.accessToken).toBe(accessFor(2))
  })
})
