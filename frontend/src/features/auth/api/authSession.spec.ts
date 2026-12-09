import { afterEach, describe, expect, it, vi } from 'vitest'

import {
  getAuthSessionRevision,
  getAuthSessionKey,
  markAuthSessionChanged,
  announceAuthSessionChange,
  onAuthSessionChange,
  withAuthSessionLock,
} from './authSession'

let unsubscribe: (() => void) | undefined
afterEach(() => {
  unsubscribe?.()
  unsubscribe = undefined
  vi.unstubAllGlobals()
})

describe('인증 세션 조정', () => {
  it('쓰기 실패 뒤에도 로컬 변경과 이후 다른 탭의 공유 변경을 모두 감지한다', () => {
    let shared = 'old-login'
    vi.stubGlobal('localStorage', {
      getItem: () => shared,
      setItem: () => {
        throw new DOMException('full', 'QuotaExceededError')
      },
    })
    const before = getAuthSessionRevision()
    markAuthSessionChanged()
    const afterLocal = getAuthSessionRevision()
    expect(afterLocal).not.toBe(before)
    expect(getAuthSessionKey(afterLocal)).not.toBe('old-login')
    shared = 'other-tab-login'
    expect(getAuthSessionRevision()).not.toBe(afterLocal)
    expect(getAuthSessionKey(getAuthSessionRevision())).toBe('other-tab-login')
  })

  it('브라우저의 같은 배타 잠금으로 인증 쿠키 응답을 직렬화한다', async () => {
    const request = vi.fn<(name: string, operation: () => Promise<string>) => Promise<string>>(
      async (_name, operation) => operation(),
    )
    vi.stubGlobal('navigator', { locks: { request } })
    await expect(withAuthSessionLock(async () => 'login')).resolves.toBe('login')
    await expect(withAuthSessionLock(async () => 'refresh')).resolves.toBe('refresh')
    expect(request.mock.calls.map(([name]) => name)).toEqual([
      'etf-auth-session',
      'etf-auth-session',
    ])
  })

  it('Web Locks가 없어도 재발급 응답이 끝난 뒤 로그인을 시작한다', async () => {
    vi.stubGlobal('navigator', {})
    let finish!: (value: string) => void
    const refresh = withAuthSessionLock(
      () =>
        new Promise<string>((resolve) => {
          finish = resolve
        }),
    )
    const login = vi.fn<() => Promise<string>>(async () => 'login')
    const next = withAuthSessionLock(login)
    await vi.waitFor(() => expect(finish).toBeTypeOf('function'))
    expect(login).not.toHaveBeenCalled()
    finish('refresh')
    await expect(refresh).resolves.toBe('refresh')
    await expect(next).resolves.toBe('login')
  })

  it('실패를 호출자에게 전달하고 다음 인증 요청은 진행한다', async () => {
    vi.stubGlobal('navigator', {})
    const error = new Error('refresh failed')
    await expect(
      withAuthSessionLock(async () => {
        throw error
      }),
    ).rejects.toBe(error)
    await expect(withAuthSessionLock(async () => 'login')).resolves.toBe('login')
  })

  it('다른 탭에 토큰 없이 인증 변경을 알리고 구독 해제 시 채널을 닫는다', () => {
    const postMessage = vi.fn<(message: string) => void>()
    const close = vi.fn<() => void>()
    let receive!: (event: MessageEvent<unknown>) => void
    class Channel {
      postMessage = postMessage
      close = close
      set onmessage(handler: (event: MessageEvent<unknown>) => void) {
        receive = handler
      }
    }
    vi.stubGlobal('BroadcastChannel', Channel)
    const listener = vi.fn<() => void>()
    unsubscribe = onAuthSessionChange(listener)
    announceAuthSessionChange()
    expect(postMessage).toHaveBeenCalledWith('changed')
    receive(new MessageEvent('message', { data: 'unknown' }))
    expect(listener).not.toHaveBeenCalled()
    receive(new MessageEvent('message', { data: 'changed' }))
    expect(listener).toHaveBeenCalledTimes(1)
    unsubscribe()
    unsubscribe = undefined
    expect(close).toHaveBeenCalledTimes(1)
  })
})
