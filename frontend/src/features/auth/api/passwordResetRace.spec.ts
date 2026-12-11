import { afterEach, expect, it, vi } from 'vitest'
import { configureAuth, http } from '@/shared/api/client'
import { resetPassword } from './authApi'

const originalAdapter = http.defaults.adapter

afterEach(() => {
  http.defaults.adapter = originalAdapter
  configureAuth(null)
})

it('비밀번호 재설정은 요청 중 로그인 세대가 바뀌어도 성공을 전달하고 Access를 보내지 않는다', async () => {
  let generation = 0
  configureAuth({
    getAccessToken: () => 'access',
    getGeneration: () => generation,
    refresh: vi.fn<() => Promise<string>>(),
    onAuthFailure: vi.fn<() => void>(),
  })
  http.defaults.adapter = async (config) => {
    expect(config.headers.Authorization).toBeUndefined()
    generation++
    return { data: undefined, status: 204, statusText: '', headers: {}, config }
  }
  await expect(resetPassword('token', 'newpassword2')).resolves.toBeUndefined()
})
