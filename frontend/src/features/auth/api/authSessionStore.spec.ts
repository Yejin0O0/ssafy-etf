import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia, disposePinia } from 'pinia'
import { markAuthSessionChanged } from './authSession'
import { useAuthStore } from '../stores/useAuthStore'

let pinia: ReturnType<typeof createPinia>
let receive: (event: MessageEvent<unknown>) => void
const postMessage = vi.fn<(message: unknown) => void>()
beforeEach(() => {
  const storage = new Map<string, string>()
  vi.stubGlobal('localStorage', {
    getItem: (key: string) => storage.get(key) ?? null,
    setItem: (key: string, value: string) => storage.set(key, value),
  })
  class Channel {
    postMessage = postMessage
    close() {}
    set onmessage(handler: (event: MessageEvent<unknown>) => void) {
      receive = handler
    }
  }
  vi.stubGlobal('BroadcastChannel', Channel)
  postMessage.mockClear()
  pinia = createPinia()
  setActivePinia(pinia)
})
afterEach(() => {
  disposePinia(pinia)
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})

describe('로그아웃 알림의 로그인 구분', () => {
  it('새 로그인 표식 쓰기만 실패해도 이전 공유 키의 늦은 로그아웃 알림은 무시한다', () => {
    window.localStorage.setItem('etf-auth-session-revision', 'old-login')
    const auth = useAuthStore()
    auth.setAccessToken('old-access')
    auth.logout()
    const oldLogout = postMessage.mock.calls.at(-1)![0]
    vi.spyOn(window.localStorage, 'setItem').mockImplementation(() => {
      throw new DOMException('full', 'QuotaExceededError')
    })
    markAuthSessionChanged()
    auth.setAccessToken('new-access')
    const generation = auth.generation
    receive(new MessageEvent('message', { data: oldLogout }))
    expect(auth.accessToken).toBe('new-access')
    expect(auth.generation).toBe(generation)
  })

  it('이전 로그인의 로그아웃 알림이 늦게 와도 새 Access와 인증 세대는 유지한다', () => {
    window.localStorage.setItem('etf-auth-session-revision', 'old-login')
    const auth = useAuthStore()
    auth.setAccessToken('old-access')
    auth.logout()
    const oldLogout = postMessage.mock.calls.at(-1)![0]
    window.localStorage.setItem('etf-auth-session-revision', 'new-login')
    auth.setAccessToken('new-access')
    const generation = auth.generation
    receive(new MessageEvent('message', { data: oldLogout }))
    expect(auth.accessToken).toBe('new-access')
    expect(auth.generation).toBe(generation)
  })

  it('현재 로그인의 로그아웃 알림은 Access를 버리고 인증 세대를 바꾼다', () => {
    window.localStorage.setItem('etf-auth-session-revision', 'same-login')
    const auth = useAuthStore()
    auth.setAccessToken('old-access')
    auth.logout()
    const logoutMessage = postMessage.mock.calls.at(-1)![0]
    auth.setAccessToken('refreshed-access')
    const generation = auth.generation
    receive(new MessageEvent('message', { data: logoutMessage }))
    expect(auth.accessToken).toBeNull()
    expect(auth.generation).toBe(generation + 1)
  })
})
