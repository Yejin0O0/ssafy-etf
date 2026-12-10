import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent } from 'vue'
import { mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '../stores/useAuthStore'
import { refreshAccessToken } from '../api/authApi'
import { onAuthSessionChange } from '../api/authSession'
import { useAccountSwitchNavigation } from './useAccountSwitchNavigation'

const push = vi.fn<(to: string) => Promise<void>>()
vi.mock('vue-router', () => ({ useRouter: () => ({ push }) }))
vi.mock('../api/authApi')
vi.mock('../api/authSession')

function accessFor(memberId: number) {
  const payload = btoa(JSON.stringify({ sub: String(memberId) })).replace(/=+$/, '')
  return `header.${payload}.signature`
}

let wrapper: VueWrapper
beforeEach(() => {
  setActivePinia(createPinia())
  vi.resetAllMocks()
  vi.mocked(onAuthSessionChange).mockImplementation(() => vi.fn<() => void>())
  push.mockResolvedValue()
  wrapper = mount(
    defineComponent({
      setup() {
        useAccountSwitchNavigation()
        return () => null
      },
    }),
  )
})
afterEach(() => wrapper.unmount())

describe('다른 탭의 계정 전환 뒤 화면 이동 (MVP-A02)', () => {
  it('다른 계정으로 바뀌면 새 계정의 기본 목록(/etfs)으로 간다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken(accessFor(1))
    vi.mocked(refreshAccessToken).mockResolvedValue({ accessToken: accessFor(2) })
    vi.mocked(onAuthSessionChange).mock.calls.at(-1)![0]()
    await vi.waitFor(() => expect(push).toHaveBeenCalledWith('/etfs'))
  })

  it('같은 계정이면 화면을 옮기지 않는다', async () => {
    const auth = useAuthStore()
    auth.setAccessToken(accessFor(1))
    vi.mocked(refreshAccessToken).mockResolvedValue({ accessToken: accessFor(1) })
    vi.mocked(onAuthSessionChange).mock.calls.at(-1)![0]()
    await vi.waitFor(() => expect(auth.isLoggedIn).toBe(true))
    expect(push).not.toHaveBeenCalled()
  })
})
