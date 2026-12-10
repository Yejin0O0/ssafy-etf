import { afterEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { configureAuth, http } from '@/shared/api'
import { useAuthStore } from '../stores/useAuthStore'
import { login, loginWithKakao, signup, signupWithKakao } from './authApi'
import {
  getAuthSessionKey,
  getAuthSessionRevision,
  isAuthSessionRestoreBlocked,
  markAuthSessionChanged,
} from './authSession'

const originalAdapter = http.defaults.adapter
const stores: ReturnType<typeof useAuthStore>[] = []
afterEach(() => {
  stores.splice(0).forEach((store) => store.$dispose())
  configureAuth(null)
  http.defaults.adapter = originalAdapter
  vi.unstubAllGlobals()
})

const agreements = {
  nickname: '테스트회원',
  agreedToTerms: true,
  agreedToPrivacy: true,
  agreedToAge14: true,
}
const operations = [
  ['이메일 로그인', () => login({ email: 'test@example.com', password: 'password1!' })],
  [
    '이메일 가입',
    () => signup({ ...agreements, verificationProof: 'proof', password: 'password1!' }),
  ],
  ['카카오 로그인', () => loginWithKakao('attempt')],
  ['카카오 가입', () => signupWithKakao({ ...agreements, signupAttemptId: 'attempt' })],
] as const

it.each(operations)(
  '%s 중 늦은 로그아웃을 받아도 성공 쿠키의 새 표식을 남긴다',
  async (_, operation) => {
    const storage = new Map<string, string>()
    vi.stubGlobal('localStorage', {
      getItem: (key: string) => storage.get(key) ?? null,
      setItem: (key: string, value: string) => storage.set(key, value),
    })
    let locked: Promise<unknown> = Promise.resolve()
    vi.stubGlobal('navigator', {
      locks: {
        request: (_name: string, work: () => Promise<unknown>) => {
          const result = locked.then(work)
          locked = result.catch(() => {})
          return result
        },
      },
    })
    let receive!: (event: MessageEvent<unknown>) => void
    const broadcast = vi.fn<(value: unknown) => void>()
    class Channel {
      set onmessage(handler: (event: MessageEvent<unknown>) => void) {
        receive = handler
      }
      postMessage = broadcast
      close() {}
    }
    vi.stubGlobal('BroadcastChannel', Channel)
    markAuthSessionChanged()
    setActivePinia(createPinia())
    const auth = useAuthStore()
    stores.push(auth)
    auth.setAccessToken('old-access')
    auth.logout()
    broadcast.mockClear()
    const before = getAuthSessionRevision()
    configureAuth({
      getAccessToken: () => auth.accessToken,
      getGeneration: () => auth.generation,
      refresh: () => auth.refresh(),
      onAuthFailure: () => auth.clearAfterAuthFailure(),
    })
    let respond!: () => void
    let finishFollow!: () => void
    http.defaults.adapter = (config) =>
      new Promise((resolve) => {
        const response = (accessToken: string) =>
          resolve({ config, status: 200, statusText: 'OK', headers: {}, data: { accessToken } })
        if (config.url === '/api/v1/auth/refresh') finishFollow = () => response('followed-access')
        else respond = () => response('stale-access')
      })
    const pending = operation().catch((error: unknown) => error)
    await vi.waitFor(() => expect(respond).toBeTypeOf('function'))
    receive(
      new MessageEvent('message', {
        data: { type: 'logout', sessionKey: getAuthSessionKey(before) },
      }),
    )
    respond()
    expect(await pending).toMatchObject({ code: 'ERR_CANCELED' })
    expect(auth.accessToken).toBeNull()
    expect(broadcast).toHaveBeenCalledWith('changed')
    expect(getAuthSessionRevision()).not.toBe(before)
    expect(isAuthSessionRestoreBlocked()).toBe(false)
    await vi.waitFor(() => expect(finishFollow).toBeTypeOf('function'))
    finishFollow()
    await vi.waitFor(() => expect(auth.accessToken).toBe('followed-access'))
    http.defaults.adapter = async (config) => ({
      config,
      status: 200,
      statusText: 'OK',
      headers: {},
      data: { accessToken: 'restored-access' },
    })
    const reloaded = useAuthStore(createPinia())
    stores.push(reloaded)
    await reloaded.restore()
    expect(reloaded.accessToken).toBe('restored-access')
  },
)
