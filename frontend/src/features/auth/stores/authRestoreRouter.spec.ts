import { describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import router from '@/router'
import { useAuthStore } from './useAuthStore'
import { refreshAccessToken } from '../api/authApi'
import { onAuthSessionChange } from '../api/authSession'

vi.mock('../api/authApi')
vi.mock('../api/authSession')

describe('복원 중 라우터 가드', () => {
  it('대기 중 다른 탭 알림이 오면 후속 재발급까지 기다린다', async () => {
    setActivePinia(createPinia())
    vi.mocked(onAuthSessionChange).mockImplementation(() => () => {})
    const finishes: ((data: { accessToken: string }) => void)[] = []
    vi.mocked(refreshAccessToken).mockImplementation(
      () => new Promise((resolve) => finishes.push(resolve)),
    )
    const auth = useAuthStore()
    void auth.restore()
    let navigated = false
    const navigation = router.push('/login').then(() => {
      navigated = true
    })
    await new Promise((resolve) => setTimeout(resolve))
    vi.mocked(onAuthSessionChange).mock.calls.at(-1)![0]()
    finishes[0]!({ accessToken: 'old' })
    await new Promise((resolve) => setTimeout(resolve))
    expect(navigated).toBe(false)
    finishes[1]!({ accessToken: 'new' })
    await navigation
    expect(router.currentRoute.value.path).toBe('/etfs')
  })
})
