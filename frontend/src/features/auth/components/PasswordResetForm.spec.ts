import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { ApiError } from '@/shared/api'
import PasswordResetForm from './PasswordResetForm.vue'
import { refreshAccessToken, resetPassword } from '../api/authApi'
import { useAuthStore } from '../stores/useAuthStore'

vi.mock('../api/authApi')
let wrapper: VueWrapper

const EXPIRED = '링크가 만료됐어요. 다시 요청해 주세요'

beforeEach(() => {
  setActivePinia(createPinia())
})
afterEach(() => {
  wrapper?.unmount()
  vi.resetAllMocks()
})

function mountForm(token?: string) {
  const router = createRouter({ history: createMemoryHistory(), routes: [] })
  wrapper = mount(PasswordResetForm, {
    props: { token },
    global: { plugins: [router, [VueQueryPlugin, { queryClient: new QueryClient() }]] },
  })
  return wrapper
}

async function fill(password: string, confirm = password) {
  await wrapper.find('input[name="newPassword"]').setValue(password)
  await wrapper.find('input[name="newPasswordConfirm"]').setValue(confirm)
}

const submitButton = () => wrapper.find('button[type="submit"]')

describe('PasswordResetForm (MVP-A04)', () => {
  it('새 비밀번호로 바꾸면 토큰과 함께 보내고 reset을 보낸다. 로그인시키지 않는다', async () => {
    vi.mocked(resetPassword).mockResolvedValue(undefined)
    mountForm('reset-token')
    await fill('newpassword2')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(resetPassword).toHaveBeenCalledWith('reset-token', 'newpassword2')
    expect(wrapper.emitted('reset')).toHaveLength(1)
  })

  it('이 브라우저에 로그인이 남아 있으면 재설정 뒤 정리해 로그인 화면으로 갈 수 있게 한다', async () => {
    vi.mocked(resetPassword).mockResolvedValue(undefined)
    const auth = useAuthStore()
    auth.setAccessToken('access')
    mountForm('reset-token')
    await fill('newpassword2')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(auth.isLoggedIn).toBe(false)
    expect(wrapper.emitted('reset')).toHaveLength(1)
  })

  it('재설정 응답 전에 새로 로그인하면 완료는 안내하고 새 로그인은 보존한다', async () => {
    let finish!: () => void
    vi.mocked(resetPassword).mockImplementation(
      () =>
        new Promise<void>((resolve) => {
          finish = resolve
        }),
    )
    const auth = useAuthStore()
    mountForm('reset-token')
    await fill('newpassword2')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    auth.setAccessToken('new-login')
    vi.mocked(refreshAccessToken).mockResolvedValue({ accessToken: 'new-login' })
    finish()
    await flushPromises()
    expect(auth.accessToken).toBe('new-login')
    expect(wrapper.emitted('reset')).toHaveLength(1)
  })

  it('요청 중 시작된 로그인도 서버가 폐기했다면 메모리를 정리하고 완료를 안내한다', async () => {
    let finish!: () => void
    vi.mocked(resetPassword).mockImplementation(
      () =>
        new Promise<void>((resolve) => {
          finish = resolve
        }),
    )
    const auth = useAuthStore()
    mountForm('reset-token')
    await fill('newpassword2')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    auth.setAccessToken('revoked-login')
    vi.mocked(refreshAccessToken).mockRejectedValue(new ApiError(401, 'AUTH_REFRESH_INVALID', []))
    finish()
    await flushPromises()
    expect(auth.isLoggedIn).toBe(false)
    expect(wrapper.emitted('reset')).toHaveLength(1)
  })

  it('재검증을 기다리는 동안 시작된 더 새 로그인은 실패 응답으로 지우지 않는다', async () => {
    let finishReset!: () => void
    let failRefresh!: (error: unknown) => void
    vi.mocked(resetPassword).mockImplementation(
      () =>
        new Promise<void>((resolve) => {
          finishReset = resolve
        }),
    )
    vi.mocked(refreshAccessToken).mockImplementation(
      () =>
        new Promise((_, reject) => {
          failRefresh = reject
        }),
    )
    const auth = useAuthStore()
    mountForm('reset-token')
    await fill('newpassword2')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    auth.setAccessToken('revoked-login')
    finishReset()
    await flushPromises()
    auth.setAccessToken('latest-login')
    failRefresh(new ApiError(401, 'AUTH_REFRESH_INVALID', []))
    await flushPromises()
    expect(auth.accessToken).toBe('latest-login')
    expect(wrapper.emitted('reset')).toHaveLength(1)
  })

  it('재설정 뒤 늦게 끝나는 복원 응답은 로그인 상태를 되살리지 않는다', async () => {
    let finish!: (data: { accessToken: string }) => void
    vi.mocked(refreshAccessToken).mockImplementation(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    vi.mocked(resetPassword).mockResolvedValue(undefined)
    const auth = useAuthStore()
    const restoring = auth.refresh().catch((error: unknown) => error)
    mountForm('reset-token')
    await fill('newpassword2')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    finish({ accessToken: 'stale-access' })
    await restoring
    expect(auth.isLoggedIn).toBe(false)
    expect(wrapper.emitted('reset')).toHaveLength(1)
  })

  it('비로그인 상태에서도 진행 중인 복원 세대를 무효화한다', async () => {
    vi.mocked(resetPassword).mockResolvedValue(undefined)
    const auth = useAuthStore()
    const generation = auth.generation
    mountForm('reset-token')
    await fill('newpassword2')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(auth.generation).toBeGreaterThan(generation)
  })

  it.each([
    ['short1a', 'short1a', '8~64자(UTF-8 72바이트 이하), 영문과 숫자를 함께 넣어 주세요'],
    ['onlyletters', 'onlyletters', '8~64자(UTF-8 72바이트 이하), 영문과 숫자를 함께 넣어 주세요'],
    ['newpassword2', 'newpassword3', '비밀번호가 같지 않아요'],
  ])(
    '규칙에 맞지 않거나 확인이 다르면(%s / %s) 안내하고 보내지 않는다',
    async (pw, confirm, msg) => {
      mountForm('reset-token')
      await fill(pw, confirm)
      expect(wrapper.text()).toContain(msg)
      expect(submitButton().attributes('disabled')).toBeDefined()
      await wrapper.find('form').trigger('submit')
      await flushPromises()
      expect(resetPassword).not.toHaveBeenCalled()
    },
  )

  it('서버가 규칙 위반(INVALID_INPUT)으로 거절하면 비밀번호 규칙을 안내한다', async () => {
    vi.mocked(resetPassword).mockRejectedValue(new ApiError(400, 'INVALID_INPUT', []))
    mountForm('reset-token')
    await fill('User1@Example.com')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(wrapper.find('[role="alert"]').text()).toContain('이메일과 다른')
    expect(wrapper.emitted('reset')).toBeUndefined()
  })

  it('만료·사용됨·무효 링크(410)면 이유를 구분하지 않고 만료 안내와 비밀번호 찾기 버튼을 보여준다', async () => {
    vi.mocked(resetPassword).mockRejectedValue(new ApiError(410, 'AUTH_PASSWORD_RESET_EXPIRED', []))
    mountForm('used-token')
    await fill('newpassword2')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(wrapper.text()).toContain(EXPIRED)
    expect(wrapper.find('form').exists()).toBe(false)
    expect(wrapper.find('a[href="/password/forgot"]').exists()).toBe(true)
  })

  it('링크에 토큰이 없으면 바로 만료 안내를 보여준다', () => {
    mountForm(undefined)
    expect(wrapper.text()).toContain(EXPIRED)
    expect(wrapper.find('a[href="/password/forgot"]').exists()).toBe(true)
  })
})
