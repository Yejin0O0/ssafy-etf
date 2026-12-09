import { beforeEach, describe, expect, it } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '@/features/auth'
import router from './index'

beforeEach(async () => {
  setActivePinia(createPinia())
  await router.replace('/community')
})

describe('로그인 라우트', () => {
  it('로그인한 사용자가 /login에 오면 /etfs로 보낸다 (MVP-A03, 랜딩은 거치지 않는다)', async () => {
    useAuthStore().setAccessToken('access')
    await router.push('/login')
    expect(router.currentRoute.value.path).toBe('/etfs')
  })
  it('로그인한 사용자가 /signup에 오면 /etfs로 보낸다 (MVP-A03, 랜딩은 거치지 않는다)', async () => {
    useAuthStore().setAccessToken('access')
    await router.push('/signup')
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
})

describe('홈 랜딩 라우트', () => {
  it('/는 홈 랜딩이다 (MVP-H01, ADR 0032)', async () => {
    await router.push('/')
    expect(router.currentRoute.value.name).toBe('home')
  })

  it('로그인 여부와 관계없이 /는 같은 랜딩이다', async () => {
    useAuthStore().setAccessToken('access')
    await router.push('/')
    expect(router.currentRoute.value.name).toBe('home')
  })

  it('/test는 없는 화면이 아니라 준비 중 화면이다', async () => {
    await router.push('/test')
    expect(router.currentRoute.value.name).toBe('risk-profile-test')
  })
})

describe('카카오 로그인 라우트', () => {
  it('/auth/callback과 /signup/kakao 화면이 있다 (화면 주소 표)', async () => {
    await router.push('/auth/callback')
    expect(router.currentRoute.value.name).toBe('auth-callback')

    await router.push('/signup/kakao')
    expect(router.currentRoute.value.name).toBe('kakao-signup')
  })

  it('로그인한 사용자가 /signup/kakao에 오면 /etfs로 보낸다', async () => {
    useAuthStore().setAccessToken('access')
    await router.push('/signup/kakao')
    expect(router.currentRoute.value.path).toBe('/etfs')
  })
})
