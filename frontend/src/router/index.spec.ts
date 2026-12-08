import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '@/features/auth'
import router from './index'

beforeEach(async () => {
  setActivePinia(createPinia())
  await router.replace('/community')
})

describe('로그인 라우트', () => {
  it('로그인한 사용자가 /login에 오면 /로 보낸다', async () => {
    useAuthStore().setAccessToken('access')
    await router.push('/login')
    expect(router.currentRoute.value.path).toBe('/')
  })
  it('비회원은 /login에 들어온다', async () => {
    await router.push('/login')
    expect(router.currentRoute.value.name).toBe('login')
  })
})

describe('ETF 목록 라우트', () => {
  it('/는 ETF 목록 화면이다 (화면 주소 표)', async () => {
    await router.push('/')
    expect(router.currentRoute.value.name).toBe('etf-list')
  })
})
