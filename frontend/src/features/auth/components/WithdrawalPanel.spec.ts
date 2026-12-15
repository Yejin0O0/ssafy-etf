import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { ApiError, configureAuth, http, NetworkError, syncQueriesWithAuth } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import WithdrawalPanel from './WithdrawalPanel.vue'
import { useAuthStore } from '../stores/useAuthStore'

let wrapper: VueWrapper
let queries: QueryClient
let stopSync: () => void
beforeEach(() => {
  // 앞 테스트의 탈퇴(로그아웃)가 남긴 복원 차단 표식이 다음 테스트로 넘어가지 않게 한다
  const storage = new Map<string, string>()
  vi.stubGlobal('localStorage', {
    getItem: (key: string) => storage.get(key) ?? null,
    setItem: (key: string, value: string) => storage.set(key, value),
  })
  setActivePinia(createPinia())
  useAuthStore().setAccessToken('access')
  queries = new QueryClient({ defaultOptions: { mutations: { retry: false } } })
  // 앱(main.ts)처럼 인증 세대가 바뀌면 캐시를 정리한다
  const auth = useAuthStore()
  stopSync = syncQueriesWithAuth(queries, {
    generation: () => auth.generation,
    isLoggedIn: () => auth.isLoggedIn,
  })
})
const adapter = http.defaults.adapter
afterEach(() => {
  stopSync()
  useToast().clear()
  configureAuth(null)
  http.defaults.adapter = adapter
  wrapper?.unmount()
  queries.clear()
  document.body.innerHTML = ''
  vi.restoreAllMocks()
  vi.unstubAllGlobals()
})
async function open(loginType: 'EMAIL' | 'KAKAO' = 'EMAIL') {
  wrapper = mount(WithdrawalPanel, {
    props: { loginType },
    attachTo: document.body,
    global: { plugins: [[VueQueryPlugin, { queryClient: queries }]] },
  })
  await wrapper.get('button').trigger('click')
  await flushPromises()
}
/** main.ts와 같은 공통 인증 처리를 연결한다 */
function useRealAuthInterceptor() {
  const auth = useAuthStore()
  configureAuth({
    getAccessToken: () => auth.accessToken,
    getGeneration: () => auth.generation,
    refresh: () => auth.refresh(),
    onAuthFailure: () => auth.clearAfterAuthFailure(),
  })
}
async function submit() {
  const input = document.querySelector('input')!
  input.value = 'secret123'
  input.dispatchEvent(new Event('input', { bubbles: true }))
  await flushPromises()
  document
    .querySelector('form')!
    .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  await flushPromises()
}
describe('WithdrawalPanel', () => {
  it('안내와 비밀번호 입력을 보여주고 취소하면 요청하지 않는다', async () => {
    const request = vi.spyOn(http, 'delete')
    await open()
    expect(document.body.textContent).toContain('글과 댓글은')
    expect(document.body.textContent).toContain('투자 성향 테스트 결과')
    expect(document.body.textContent).toContain('관심 ETF')
    expect(document.querySelector('button[type="submit"]')?.hasAttribute('disabled')).toBe(true)
    const cancel = [...document.querySelectorAll('button')].find((b) => b.textContent === '취소')!
    cancel.click()
    await flushPromises()
    expect(document.querySelector('[role="dialog"]')).toBeNull()
    expect(request).not.toHaveBeenCalled()
  })
  it('성공하면 현재 계정을 로그아웃하고 캐시를 비운다', async () => {
    vi.spyOn(http, 'delete').mockResolvedValue({ status: 204 })
    queries.setQueryData(['private'], { nickname: '이전회원' })
    await open()
    await submit()
    expect(http.delete).toHaveBeenCalledWith('/api/v1/members/me', {
      data: { password: 'secret123' },
      skipAuthRefresh: true,
      onStaleAuthResponse: expect.any(Function),
    })
    expect(useAuthStore().isLoggedIn).toBe(false)
    expect(queries.getQueryData(['private'])).toBeUndefined()
    expect(wrapper.emitted('withdrawn')).toHaveLength(1)
  })
  it('가입 규칙 최대 길이인 64코드 포인트 비밀번호를 자르지 않고 보낸다', async () => {
    vi.spyOn(http, 'delete').mockResolvedValue({ status: 204 })
    const password = 'a1' + 'b'.repeat(60) + '😀😀'
    expect([...password]).toHaveLength(64)
    expect(password.length).toBe(66)
    await open()
    const input = document.querySelector('input')!
    // 64코드 포인트는 UTF-16으로 최대 128단위이므로 모든 조합을 입력할 수 있어야 한다
    expect(input.maxLength === -1 || input.maxLength >= 128).toBe(true)
    input.value = password
    input.dispatchEvent(new Event('input', { bubbles: true }))
    await flushPromises()
    document
      .querySelector('form')!
      .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
    await flushPromises()
    expect(http.delete).toHaveBeenCalledWith('/api/v1/members/me', {
      data: { password },
      skipAuthRefresh: true,
      onStaleAuthResponse: expect.any(Function),
    })
  })
  it('비밀번호가 아닌 사유의 400은 비밀번호 오류로 안내하지 않는다', async () => {
    vi.spyOn(http, 'delete').mockRejectedValue(new ApiError(400, 'INVALID_INPUT', []))
    await open()
    await submit()
    const alert = document.querySelector('[role="alert"]')?.textContent
    expect(alert).toContain('탈퇴를 완료하지 못했어요')
    expect(alert).not.toContain('비밀번호')
  })
  it('비밀번호 오류는 입력 옆에 표시하고 재시도할 수 있다', async () => {
    vi.spyOn(http, 'delete').mockRejectedValue(
      new ApiError(400, 'MEMBER_WITHDRAWAL_PASSWORD_MISMATCH', []),
    )
    await open()
    await submit()
    expect(document.querySelector('[role="alert"]')?.textContent).toContain('비밀번호를 확인')
    expect(document.querySelector('input')?.value).toBe('')
    expect(useAuthStore().isLoggedIn).toBe(true)
    expect(wrapper.emitted('withdrawn')).toBeUndefined()
  })
  it('탈퇴 확인이 잠기면 잠금 안내를 입력 옆에 보여주고 탈퇴하지 않는다 (MVP-A06)', async () => {
    vi.spyOn(http, 'delete').mockRejectedValue(new ApiError(429, 'MEMBER_WITHDRAWAL_LOCKED', []))
    await open()
    await submit()
    expect(document.querySelector('[role="alert"]')?.textContent).toContain(
      '비밀번호를 여러 번 틀렸어요. 10분 뒤 다시 시도해 주세요',
    )
    expect(document.querySelector('input')?.value).toBe('')
    expect(useAuthStore().isLoggedIn).toBe(true)
    expect(wrapper.emitted('withdrawn')).toBeUndefined()
  })
  it('처리 중 중복 제출과 창 닫기를 막는다', async () => {
    let finish!: (value: object) => void
    const request = vi.spyOn(http, 'delete').mockImplementation(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    await open()
    await submit()
    document.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }))
    document.querySelector('[data-scrim]')!.dispatchEvent(new Event('click', { bubbles: true }))
    await flushPromises()
    expect(request).toHaveBeenCalledTimes(1)
    expect(document.querySelector('[role="dialog"]')).not.toBeNull()
    expect(document.querySelector('input')?.disabled).toBe(true)
    finish({ status: 204 })
    await flushPromises()
  })
  it.each(['204 응답', '타임아웃'])(
    '탈퇴 요청을 보낸 뒤 계정이 바뀌면 %s 이후에도 새 계정과 캐시를 보존한다',
    async (result) => {
      useRealAuthInterceptor()
      let finish!: () => void
      http.defaults.adapter = (config) =>
        new Promise((resolve, reject) => {
          finish = () => {
            if (result === '타임아웃') {
              reject(Object.assign(new Error('timeout'), { code: 'ECONNABORTED', config }))
            } else {
              resolve({ status: 204, statusText: '', data: null, headers: {}, config })
            }
          }
        })
      await open()
      await submit()
      useAuthStore().setAccessToken('new-account')
      queries.setQueryData(['new-private'], 'new data')
      finish()
      await flushPromises()
      expect(useAuthStore().accessToken).toBe('new-account')
      expect(queries.getQueryData(['new-private'])).toBe('new data')
      expect(wrapper.emitted('withdrawn')).toBeUndefined()
      expect(useToast().toasts.value).toHaveLength(0)
    },
  )
})

describe('카카오 계정 탈퇴 (#139)', () => {
  const confirmButton = () => document.querySelector<HTMLButtonElement>('button[type="submit"]')!
  const confirm = async () => {
    confirmButton().click()
    await flushPromises()
  }
  it('비밀번호 없이 삭제와 카카오 연결 해제 요청을 안내하고, 취소하면 요청하지 않는다', async () => {
    const request = vi.spyOn(http, 'delete')
    await open('KAKAO')
    const text = document.body.textContent
    expect(text).toContain('투자 성향 테스트 결과')
    expect(text).toContain('관심 ETF')
    expect(text).toContain('글과 댓글은')
    expect(text).toContain('카카오 계정과의 연결 해제를 요청해요')
    expect(document.querySelector('input')).toBeNull()
    expect(confirmButton().hasAttribute('disabled')).toBe(false)
    const cancel = [...document.querySelectorAll('button')].find((b) => b.textContent === '취소')!
    cancel.click()
    await flushPromises()
    expect(document.querySelector('[role="dialog"]')).toBeNull()
    expect(request).not.toHaveBeenCalled()
  })
  it('확인 버튼을 누르면 비밀번호 없이 탈퇴하고 로그아웃한다', async () => {
    const request = vi.spyOn(http, 'delete').mockResolvedValue({ status: 204 })
    await open('KAKAO')
    await confirm()
    expect(request).toHaveBeenCalledWith('/api/v1/members/me', {
      skipAuthRefresh: true,
      onStaleAuthResponse: expect.any(Function),
    })
    expect(request.mock.calls[0]![1]).not.toHaveProperty('data')
    expect(useAuthStore().isLoggedIn).toBe(false)
    expect(wrapper.emitted('withdrawn')).toHaveLength(1)
  })
  it('처리 중에는 다시 누를 수 없다', async () => {
    let finish!: (value: object) => void
    const request = vi
      .spyOn(http, 'delete')
      .mockReturnValue(new Promise((resolve) => (finish = resolve)))
    await open('KAKAO')
    await confirm()
    expect(confirmButton().hasAttribute('disabled')).toBe(true)
    expect(confirmButton().textContent).toContain('탈퇴 처리 중')
    await confirm()
    expect(request).toHaveBeenCalledTimes(1)
    finish({ status: 204 })
    await flushPromises()
  })
  it('다른 탭이 먼저 탈퇴시켜 MEMBER_NOT_FOUND면 탈퇴된 것으로 정리한다', async () => {
    vi.spyOn(http, 'delete').mockRejectedValue(new ApiError(404, 'MEMBER_NOT_FOUND', []))
    await open('KAKAO')
    await confirm()
    expect(useAuthStore().isLoggedIn).toBe(false)
    expect(wrapper.emitted('withdrawn')).toHaveLength(1)
    expect(document.querySelector('[role="alert"]')).toBeNull()
  })
  it('실패하면 다시 시도할 수 있다', async () => {
    const request = vi
      .spyOn(http, 'delete')
      .mockRejectedValueOnce(new ApiError(503, 'UNKNOWN', []))
      .mockResolvedValue({ status: 204 })
    await open('KAKAO')
    await confirm()
    expect(document.querySelector('[role="alert"]')?.textContent).toContain(
      '탈퇴를 완료하지 못했어요',
    )
    expect(useAuthStore().isLoggedIn).toBe(true)
    await confirm()
    expect(request).toHaveBeenCalledTimes(2)
    expect(wrapper.emitted('withdrawn')).toHaveLength(1)
  })
})
describe('탈퇴는 확인한 계정에만 적용한다 (#132)', () => {
  // 회원 ID(sub)만 담은 Access 토큰 모양. 서명은 FE가 확인하지 않는다
  function accessFor(memberId: number, suffix = '') {
    const payload = btoa(JSON.stringify({ sub: String(memberId) })).replace(/=+$/, '')
    return `header.${payload}.signature${suffix}`
  }
  /** 첫 탈퇴 요청은 Access 만료로 거절되고, 재발급은 공유 쿠키를 따라 refreshed를 준다 */
  function setUp(refreshed: string) {
    const auth = useAuthStore()
    auth.setAccessToken(accessFor(1))
    useRealAuthInterceptor()
    // 탈퇴 요청이 받은 Authorization 헤더
    const removals: unknown[] = []
    http.defaults.adapter = async (config) => {
      if (config.url === '/api/v1/auth/refresh')
        return {
          config,
          status: 200,
          statusText: 'OK',
          headers: {},
          data: { accessToken: refreshed },
        }
      removals.push(config.headers.Authorization)
      if (config.headers.Authorization === `Bearer ${accessFor(1)}`)
        throw { config, response: { status: 401, data: { code: 'AUTH_TOKEN_EXPIRED' } } }
      return { config, status: 204, statusText: 'No Content', headers: {}, data: '' }
    }
    return { auth, removals }
  }

  it('다른 탭의 로그인으로 쿠키가 다른 계정이 되면 만료 후 재시도를 새 계정으로 보내지 않는다', async () => {
    const { auth, removals } = setUp(accessFor(2))
    const logout = vi.spyOn(auth, 'logout')
    await open()
    await submit()
    expect(removals).toEqual([`Bearer ${accessFor(1)}`])
    expect(auth.accessToken).toBe(accessFor(2))
    expect(logout).not.toHaveBeenCalled()
    expect(wrapper.emitted('withdrawn')).toBeUndefined()
  })

  it('이때 탈퇴하지 않았다고 안내하고 새 계정의 캐시를 바꾸지 않는다', async () => {
    const { auth } = setUp(accessFor(2))
    // 계정 전환 뒤 새 계정 화면이 조회한 데이터
    auth.onAccountSwitch(() => queries.setQueryData(['new-private'], 'new data'))
    await open()
    await submit()
    expect(useToast().toasts.value.map((toast) => toast.message)).toEqual([
      '로그인 상태가 바뀌어 탈퇴하지 않았어요. 탈퇴하려면 다시 확인해 주세요.',
    ])
    expect(queries.getQueryData(['new-private'])).toBe('new data')
    expect(auth.isLoggedIn).toBe(true)
  })

  it('같은 계정의 Access만 만료되면 재발급한 Access로 한 번 다시 보내 탈퇴한다', async () => {
    const { auth, removals } = setUp(accessFor(1, '-renewed'))
    await open()
    await submit()
    expect(removals).toEqual([`Bearer ${accessFor(1)}`, `Bearer ${accessFor(1, '-renewed')}`])
    expect(wrapper.emitted('withdrawn')).toHaveLength(1)
    expect(auth.isLoggedIn).toBe(false)
    expect(useToast().toasts.value).toHaveLength(0)
  })
})

it('탈퇴 응답 처리가 끝나야 다음 인증 세션 요청을 실행한다', async () => {
  const { withAuthSessionLock } = await import('../api/authSession')
  let finish!: (value: object) => void
  vi.spyOn(http, 'delete').mockImplementation(
    () =>
      new Promise((resolve) => {
        finish = resolve
      }),
  )
  await open()
  await submit()
  let nextSessionStarted = false
  const nextSession = withAuthSessionLock(async () => {
    nextSessionStarted = true
  })
  await flushPromises()
  expect(nextSessionStarted).toBe(false)
  finish({ status: 204 })
  await flushPromises()
  await nextSession
  expect(nextSessionStarted).toBe(true)
})

it('만료 시 잠금을 놓고 재발급한 뒤 탈퇴를 한 번 다시 시도한다', async () => {
  const { withAuthSessionLock } = await import('../api/authSession')
  const refresh = vi
    .spyOn(useAuthStore(), 'refresh')
    .mockImplementation(() => withAuthSessionLock(async () => 'refreshed'))
  const remove = vi
    .spyOn(http, 'delete')
    .mockRejectedValueOnce(new ApiError(401, 'AUTH_TOKEN_EXPIRED', []))
    .mockResolvedValue({ status: 204 })
  await open()
  await submit()
  expect(refresh).toHaveBeenCalledTimes(1)
  expect(remove).toHaveBeenCalledTimes(2)
  expect(wrapper.emitted('withdrawn')).toHaveLength(1)
  expect(useAuthStore().isLoggedIn).toBe(false)
})

it('재발급이 AUTH_REFRESH_INVALID로 실패하면 이 탭만 로그아웃하고 캐시를 비운다', async () => {
  const logout = vi.spyOn(useAuthStore(), 'logout')
  vi.spyOn(useAuthStore(), 'refresh').mockRejectedValue(
    new ApiError(401, 'AUTH_REFRESH_INVALID', []),
  )
  vi.spyOn(http, 'delete').mockRejectedValue(new ApiError(401, 'AUTH_TOKEN_EXPIRED', []))
  queries.setQueryData(['private'], { nickname: '이전회원' })
  await open()
  await submit()
  expect(useAuthStore().isLoggedIn).toBe(false)
  expect(queries.getQueryData(['private'])).toBeUndefined()
  expect(wrapper.emitted('withdrawn')).toBeUndefined()
  // 다른 탭에 로그아웃을 알리거나 공유 로그인 복원을 막지 않는다
  expect(logout).not.toHaveBeenCalled()
})

it('재발급이 AUTH_REFRESH_REUSED로 실패해도 이 탭만 로그아웃하고 캐시를 비운다', async () => {
  const logout = vi.spyOn(useAuthStore(), 'logout')
  vi.spyOn(useAuthStore(), 'refresh').mockRejectedValue(
    new ApiError(401, 'AUTH_REFRESH_REUSED', []),
  )
  vi.spyOn(http, 'delete').mockRejectedValue(new ApiError(401, 'AUTH_TOKEN_EXPIRED', []))
  queries.setQueryData(['private'], { nickname: '이전회원' })
  await open()
  await submit()
  expect(useAuthStore().isLoggedIn).toBe(false)
  expect(queries.getQueryData(['private'])).toBeUndefined()
  expect(wrapper.emitted('withdrawn')).toBeUndefined()
  expect(logout).not.toHaveBeenCalled()
})

it('재발급이 실패하기 전에 계정이 바뀌면 새 계정과 캐시를 보존한다', async () => {
  const auth = useAuthStore()
  vi.spyOn(auth, 'refresh').mockImplementation(async () => {
    auth.setAccessToken('new-account')
    queries.setQueryData(['new-private'], 'new data')
    throw new ApiError(401, 'AUTH_REFRESH_INVALID', [])
  })
  vi.spyOn(http, 'delete').mockRejectedValue(new ApiError(401, 'AUTH_TOKEN_EXPIRED', []))
  await open()
  await submit()
  expect(auth.accessToken).toBe('new-account')
  expect(queries.getQueryData(['new-private'])).toBe('new data')
  expect(wrapper.emitted('withdrawn')).toBeUndefined()
})

describe('탈퇴 응답을 받지 못하면 내 정보를 다시 조회해 상태를 맞춘다', () => {
  it('다시 조회가 MEMBER_NOT_FOUND면 탈퇴된 것으로 정리한다', async () => {
    vi.spyOn(http, 'delete').mockRejectedValue(new NetworkError('timeout'))
    vi.spyOn(http, 'get').mockRejectedValue(new ApiError(404, 'MEMBER_NOT_FOUND', []))
    queries.setQueryData(['private'], { nickname: '이전회원' })
    await open()
    await submit()
    expect(useAuthStore().isLoggedIn).toBe(false)
    expect(queries.getQueryData(['private'])).toBeUndefined()
    expect(wrapper.emitted('withdrawn')).toHaveLength(1)
  })
  it('다시 조회가 AUTH_TOKEN_INVALID면 탈퇴 완료로 보지 않고 이 탭의 로그인만 정리한다', async () => {
    // 다른 기기의 비밀번호 재설정으로 로그인 묶음만 끝나도 같은 응답이 온다
    const auth = useAuthStore()
    useRealAuthInterceptor()
    const logout = vi.spyOn(auth, 'logout')
    http.defaults.adapter = async (config) => {
      if (config.method === 'delete') throw { config, code: 'ECONNABORTED' }
      throw { config, response: { status: 401, data: { code: 'AUTH_TOKEN_INVALID' } } }
    }
    queries.setQueryData(['private'], { nickname: '이전회원' })
    await open()
    await submit()
    expect(auth.isLoggedIn).toBe(false)
    expect(queries.getQueryData(['private'])).toBeUndefined()
    expect(wrapper.emitted('withdrawn')).toBeUndefined()
    expect(logout).not.toHaveBeenCalled()
  })
  it('다시 조회 중 Access가 만료되고 재발급이 네트워크 오류면 로그인을 유지하고 오류를 안내한다', async () => {
    const auth = useAuthStore()
    useRealAuthInterceptor()
    const refresh = vi.spyOn(auth, 'refresh').mockRejectedValue(new NetworkError('offline'))
    http.defaults.adapter = async (config) => {
      if (config.method === 'delete') throw { config, code: 'ECONNABORTED' }
      throw { config, response: { status: 401, data: { code: 'AUTH_TOKEN_EXPIRED' } } }
    }
    await open()
    await submit()
    expect(refresh).toHaveBeenCalledTimes(1)
    expect(auth.accessToken).toBe('access')
    expect(document.querySelector('[role="alert"]')?.textContent).toContain(
      '탈퇴를 완료하지 못했어요',
    )
    expect(wrapper.emitted('withdrawn')).toBeUndefined()
  })
  it('다시 조회 중 Access가 만료되면 직접 재발급한 뒤 한 번 더 조회한다', async () => {
    const auth = useAuthStore()
    vi.spyOn(auth, 'refresh').mockResolvedValue('refreshed')
    vi.spyOn(http, 'delete').mockRejectedValue(new NetworkError('timeout'))
    const get = vi
      .spyOn(http, 'get')
      .mockRejectedValueOnce(new ApiError(401, 'AUTH_TOKEN_EXPIRED', []))
      .mockResolvedValue({ data: { nickname: '새닉네임' } })
    await open()
    await submit()
    expect(get).toHaveBeenCalledTimes(2)
    expect(get).toHaveBeenCalledWith(
      '/api/v1/members/me',
      expect.objectContaining({ skipAuthRefresh: true }),
    )
    expect(auth.isLoggedIn).toBe(true)
    expect(queries.getQueryData(['my-info', auth.generation])).toEqual({ nickname: '새닉네임' })
    expect(wrapper.emitted('withdrawn')).toBeUndefined()
  })
  it('재발급 뒤 다시 보낸 탈퇴 요청이 타임아웃돼도 다시 조회해 탈퇴된 것으로 정리한다', async () => {
    const { withAuthSessionLock } = await import('../api/authSession')
    vi.spyOn(useAuthStore(), 'refresh').mockImplementation(() =>
      withAuthSessionLock(async () => 'refreshed'),
    )
    const remove = vi
      .spyOn(http, 'delete')
      .mockRejectedValueOnce(new ApiError(401, 'AUTH_TOKEN_EXPIRED', []))
      .mockRejectedValue(new NetworkError('timeout'))
    vi.spyOn(http, 'get').mockRejectedValue(new ApiError(404, 'MEMBER_NOT_FOUND', []))
    await open()
    await submit()
    expect(remove).toHaveBeenCalledTimes(2)
    expect(useAuthStore().isLoggedIn).toBe(false)
    expect(wrapper.emitted('withdrawn')).toHaveLength(1)
  })
  it('다시 조회 중 재발급이 AUTH_REFRESH_INVALID로 실패하면 탈퇴 완료 없이 로그아웃한다', async () => {
    vi.spyOn(http, 'delete').mockRejectedValue(new NetworkError('offline'))
    vi.spyOn(http, 'get').mockRejectedValue(new ApiError(401, 'AUTH_TOKEN_EXPIRED', []))
    vi.spyOn(useAuthStore(), 'refresh').mockRejectedValue(
      new ApiError(401, 'AUTH_REFRESH_INVALID', []),
    )
    await open()
    await submit()
    expect(useAuthStore().isLoggedIn).toBe(false)
    expect(wrapper.emitted('withdrawn')).toBeUndefined()
  })
  it('다시 조회 중 재발급이 AUTH_REFRESH_REUSED로 실패해도 탈퇴 완료 없이 로그아웃한다', async () => {
    vi.spyOn(http, 'delete').mockRejectedValue(new NetworkError('timeout'))
    vi.spyOn(http, 'get').mockRejectedValue(new ApiError(401, 'AUTH_TOKEN_EXPIRED', []))
    vi.spyOn(useAuthStore(), 'refresh').mockRejectedValue(
      new ApiError(401, 'AUTH_REFRESH_REUSED', []),
    )
    queries.setQueryData(['private'], { nickname: '이전회원' })
    await open()
    await submit()
    expect(useAuthStore().isLoggedIn).toBe(false)
    expect(queries.getQueryData(['private'])).toBeUndefined()
    expect(wrapper.emitted('withdrawn')).toBeUndefined()
  })
  it('내 정보가 그대로 조회되면 로그인을 유지하고 조회한 내 정보를 캐시에 둔다', async () => {
    const auth = useAuthStore()
    vi.spyOn(http, 'delete').mockRejectedValue(new NetworkError('timeout'))
    vi.spyOn(http, 'get').mockResolvedValue({ data: { nickname: '새닉네임' } })
    await open()
    await submit()
    expect(auth.isLoggedIn).toBe(true)
    expect(queries.getQueryData(['my-info', auth.generation])).toEqual({ nickname: '새닉네임' })
    expect(document.querySelector('[role="alert"]')?.textContent).toContain(
      '탈퇴를 완료하지 못했어요',
    )
    expect(wrapper.emitted('withdrawn')).toBeUndefined()
  })
  it('다시 조회도 네트워크 오류면 로그인을 유지하고 오류를 안내한다', async () => {
    vi.spyOn(http, 'delete').mockRejectedValue(new NetworkError('timeout'))
    const get = vi.spyOn(http, 'get').mockRejectedValue(new NetworkError('offline'))
    await open()
    await submit()
    expect(get).toHaveBeenCalledWith('/api/v1/members/me', expect.anything())
    expect(useAuthStore().isLoggedIn).toBe(true)
    expect(document.querySelector('[role="alert"]')?.textContent).toContain(
      '탈퇴를 완료하지 못했어요',
    )
    expect(wrapper.emitted('withdrawn')).toBeUndefined()
  })
  it('다시 조회 중 계정이 바뀌면 새 계정과 캐시를 보존한다', async () => {
    const auth = useAuthStore()
    vi.spyOn(http, 'delete').mockRejectedValue(new NetworkError('timeout'))
    vi.spyOn(http, 'get').mockImplementation(async () => {
      auth.setAccessToken('new-account')
      queries.setQueryData(['new-private'], 'new data')
      throw new ApiError(401, 'AUTH_TOKEN_INVALID', [])
    })
    await open()
    await submit()
    expect(auth.accessToken).toBe('new-account')
    expect(queries.getQueryData(['new-private'])).toBe('new data')
    expect(wrapper.emitted('withdrawn')).toBeUndefined()
    expect(useToast().toasts.value).toHaveLength(0)
  })
})
