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
    // 가드는 /로 보내고, 랜딩이 생기기 전까지 /는 /etfs로 이어진다
    expect(router.currentRoute.value.path).toBe('/etfs')
  })
  it('비회원은 /login에 들어온다', async () => {
    await router.push('/login')
    expect(router.currentRoute.value.name).toBe('login')
  })
})

describe('ETF 목록 라우트', () => {
  it('/etfs는 ETF 목록 화면이다 (화면 주소 표, ADR 0032)', async () => {
    await router.push('/etfs')
    expect(router.currentRoute.value.name).toBe('etf-list')
  })

  // 랜딩(home/01)이 생기기 전까지 /는 목록으로 보낸다. 로그인 뒤 /로 보내는 곳이 빈 화면으로 가지 않게 한다
  it('랜딩이 생기기 전까지 /에 들어오면 /etfs로 보낸다', async () => {
    await router.push('/')
    expect(router.currentRoute.value.path).toBe('/etfs')
  })
})

describe('카카오 로그인 라우트', () => {
  it('/auth/callback과 /signup/kakao 화면이 있다 (화면 주소 표)', async () => {
    await router.push('/auth/callback')
    expect(router.currentRoute.value.name).toBe('auth-callback')

    await router.push('/signup/kakao')
    expect(router.currentRoute.value.name).toBe('kakao-signup')
  })

  it('로그인한 사용자가 /signup/kakao에 오면 목록으로 보낸다', async () => {
    useAuthStore().setAccessToken('access')
    await router.push('/signup/kakao')
    expect(router.currentRoute.value.path).toBe('/etfs')
  })
})
