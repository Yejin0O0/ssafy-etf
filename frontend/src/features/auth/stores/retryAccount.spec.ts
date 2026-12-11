import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { configureAuth, http } from '@/shared/api'
import { useAuthStore } from './useAuthStore'

// 재발급 뒤 재시도를 요청을 시작한 계정으로만 보낸다 (#58, MVP-A02 보충: 인증 상태 변경 중 요청)
const adapter = http.defaults.adapter
beforeEach(() => {
  const storage = new Map<string, string>()
  vi.stubGlobal('localStorage', {
    getItem: (key: string) => storage.get(key) ?? null,
    setItem: (key: string, value: string) => storage.set(key, value),
  })
  vi.stubGlobal('BroadcastChannel', undefined)
  setActivePinia(createPinia())
})
afterEach(() => {
  configureAuth(null)
  http.defaults.adapter = adapter
  vi.unstubAllGlobals()
})

// 회원 ID(sub)만 담은 Access 토큰 모양. 서명은 FE가 확인하지 않는다
function accessFor(memberId: number, suffix = '') {
  const payload = btoa(JSON.stringify({ sub: String(memberId) })).replace(/=+$/, '')
  return `header.${payload}.signature${suffix}`
}

/** 인증 저장소를 공통 HTTP 클라이언트에 연결하고, 재발급이 refreshed를 돌려주게 한다 */
function setUp(refreshed: string) {
  const store = useAuthStore()
  store.setAccessToken(accessFor(1))
  configureAuth({
    getAccessToken: () => store.accessToken,
    getGeneration: () => store.generation,
    refresh: () => store.refresh(),
    onAuthFailure: () => store.clearAfterAuthFailure(),
  })
  // 회원 쓰기 요청이 받은 Authorization 헤더
  const follow = vi.fn<(authorization: unknown) => void>()
  http.defaults.adapter = async (config) => {
    // 다른 탭이 Refresh 쿠키를 바꿨어도 이 탭은 아직 그 알림을 처리하지 않았다
    if (config.url === '/api/v1/auth/refresh')
      return {
        config,
        status: 200,
        statusText: 'OK',
        headers: {},
        data: { accessToken: refreshed },
      }
    follow(config.headers.Authorization)
    if (config.headers.Authorization === `Bearer ${accessFor(1)}`)
      throw { config, response: { status: 401, data: { code: 'AUTH_TOKEN_EXPIRED' } } }
    return { config, status: 204, statusText: 'No Content', headers: {}, data: 'followed' }
  }
  return { store, follow }
}

describe('재발급 뒤 재시도 (#58)', () => {
  it('같은 계정의 Access만 만료되면 재발급한 토큰으로 원래 요청을 한 번 다시 보낸다', async () => {
    const { store, follow } = setUp(accessFor(1, 'new'))
    const generation = store.generation
    await expect(http.put('/api/v1/members/2/follow')).resolves.toMatchObject({ data: 'followed' })
    expect(follow).toHaveBeenCalledTimes(2)
    expect(follow).toHaveBeenLastCalledWith(`Bearer ${accessFor(1, 'new')}`)
    expect(store.generation).toBe(generation)
    store.$dispose()
  })

  it('재발급으로 다른 계정의 Access를 받으면 원래 요청을 다시 보내지 않고 이전 계정의 결과로 반영하지 않는다', async () => {
    const { store, follow } = setUp(accessFor(2))
    const switched = vi.fn<() => void>()
    store.onAccountSwitch(switched)
    const generation = store.generation
    await expect(http.put('/api/v1/members/2/follow')).rejects.toMatchObject({
      code: 'ERR_CANCELED',
    })
    expect(follow).toHaveBeenCalledTimes(1)
    // 세대가 바뀌면 main.ts가 이전 계정의 조회 캐시를 비운다. 화면은 계정 전환 처리로 기본 목록에 간다
    expect(store.generation).toBe(generation + 1)
    expect(store.accessToken).toBe(accessFor(2))
    expect(switched).toHaveBeenCalledTimes(1)
    store.$dispose()
  })
})
