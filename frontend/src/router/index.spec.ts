import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '@/features/auth'
import { peekPendingRatingTicker, savePendingRating } from '@/features/evaluation'
import { http } from '@/shared/api'
import router from './index'
import { isMemberOnly } from './memberOnly'

afterEach(() => vi.restoreAllMocks())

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

describe('로그인 뒤 평가 이어서 반영 (#239)', () => {
  afterEach(() => sessionStorage.clear())

  it('앱 라우터는 로그인 화면을 떠나 다른 화면에 가면 보관한 평가 선택을 지운다', async () => {
    await router.push('/etf/000000')
    savePendingRating({ ticker: '000000', choice: 'LIKE' })
    await router.push('/login?returnTo=%2Fetf%2F000000')
    expect(peekPendingRatingTicker()).toBe('000000')

    await router.push('/')

    expect(peekPendingRatingTicker()).toBeNull()
  })
})

describe('내 정보 라우트', () => {
  it('비회원이 /me에 오면 /me를 돌아갈 곳으로 두고 로그인 화면으로 보낸다 (MVP-A05)', async () => {
    await router.push('/me')
    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.returnTo).toBe('/me')
  })
  it.each([
    ['/me', true],
    ['/community?tab=following&page=2', true],
    ['/community', false],
    ['/community/new', true],
    ['/community?tab=all', false],
    ['/community/7/edit', true],
    ['/community/7', false],
    ['/etfs', false],
    ['/interest-etfs', true],
  ])('로그인 화면 닫기가 판단하는 회원 화면: %s → %s', (path, memberOnly) => {
    expect(isMemberOnly(router.resolve(path))).toBe(memberOnly)
  })
  it('회원은 /me에 들어온다 (MVP-A05)', async () => {
    useAuthStore().setAccessToken('access')
    await router.push('/me')
    expect(router.currentRoute.value.name).toBe('my-info')
  })
})

describe('관심 ETF 라우트 (MVP-W03)', () => {
  it('비회원이 /interest-etfs에 오면 이 주소를 돌아갈 곳으로 두고 로그인 화면으로 보낸다', async () => {
    await router.push('/interest-etfs')
    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.returnTo).toBe('/interest-etfs')
  })
  it('회원은 /interest-etfs에 들어온다', async () => {
    useAuthStore().setAccessToken('access')
    await router.push('/interest-etfs')
    expect(router.currentRoute.value.name).toBe('interest-etfs')
  })
})

describe('글쓰기 라우트 (MVP-C03)', () => {
  it('비회원이 /community/new 주소로 오면 같은 주소를 돌아갈 곳으로 두고 로그인 화면으로 보낸다', async () => {
    await router.push('/community/new')
    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.returnTo).toBe('/community/new')
  })
  it('회원은 /community/new 글쓰기 화면에 들어온다 (글 상세 주소로 읽지 않는다)', async () => {
    useAuthStore().setAccessToken('access')
    await router.push('/community/new')
    expect(router.currentRoute.value.name).toBe('community-new')
  })
})

describe('글 수정 라우트 (MVP-C04)', () => {
  it('비회원이 /community/7/edit 주소로 오면 같은 주소를 돌아갈 곳으로 두고 로그인 화면으로 보낸다', async () => {
    await router.push('/community/7/edit')
    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.returnTo).toBe('/community/7/edit')
  })
  it('회원은 /community/7/edit 수정 화면에 들어온다', async () => {
    useAuthStore().setAccessToken('access')
    vi.spyOn(http, 'get').mockReturnValue(new Promise(() => {}))
    await router.push('/community/7/edit')
    expect(router.currentRoute.value.name).toBe('community-post-edit')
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

  it('/test는 투자 스타일 테스트 화면이다', async () => {
    await router.push('/test')
    expect(router.currentRoute.value.name).toBe('risk-profile-test')
  })

  it('/test/shared/S-M-I는 공유 화면이고, 유형 코드가 없는 /test/shared는 시작 화면으로 간다 (MVP-T09)', async () => {
    await router.push('/test/shared/S-M-I?period=lt1y&topic=ai&ref=share')
    expect(router.currentRoute.value.name).toBe('risk-profile-shared')

    await router.push('/test/shared')
    expect(router.currentRoute.value.name).toBe('risk-profile-test')
  })

  it('/test/result는 없는 화면이 아니라 결과 자리 화면이다 (회원은 ?view=account)', async () => {
    await router.push('/test/result?view=account')
    expect(router.currentRoute.value.name).toBe('risk-profile-result')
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

describe('새로고침 뒤 화면 가드 (MVP-A02)', () => {
  function pendingRefresh() {
    let finish!: (response: { data: { accessToken: string } }) => void
    vi.spyOn(http, 'post').mockImplementation(
      () =>
        new Promise((resolve) => {
          finish = resolve
        }),
    )
    return async (accessToken: string) => {
      // 재발급은 세션 잠금을 거쳐 비동기로 시작한다
      await vi.waitFor(() => expect(finish).toBeTypeOf('function'))
      finish({ data: { accessToken } })
    }
  }

  it.each(['/login', '/signup'])(
    '로그인한 사용자가 새로고침한 뒤 %s에 오면 복원을 기다렸다가 /etfs로 보낸다',
    async (path) => {
      const finish = pendingRefresh()
      void useAuthStore().restore()
      const navigation = router.push(path)
      await finish('restored')
      await navigation
      expect(router.currentRoute.value.path).toBe('/etfs')
    },
  )

  it('복원이 실패하면 비회원으로 /login에 들어온다', async () => {
    vi.spyOn(http, 'post').mockRejectedValue(new Error('쿠키 없음'))
    void useAuthStore().restore()
    await router.push('/login')
    expect(router.currentRoute.value.name).toBe('login')
  })
})

describe('ETF 비교 라우트 (CMP-01)', () => {
  it('비회원도 /compare에 들어온다', async () => {
    await router.push('/compare?codes=000001,000002')
    expect(router.currentRoute.value.name).toBe('compare')
    expect(router.currentRoute.value.query.codes).toBe('000001,000002')
  })
})
