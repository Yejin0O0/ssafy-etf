import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import LoginPage from './LoginPage.vue'

const { replace, query } = vi.hoisted(() => ({
  replace: vi.fn<(to: unknown) => void>(),
  query: {} as { returnTo?: string; error?: string; notice?: string },
}))
// 실제 라우트의 회원 화면 판단은 router/index.spec이 확인한다. 여기서는 /me와 커뮤니티 팔로잉 탭만 흉내 낸다
const resolve = (to: string) => {
  const url = new URL(to, 'http://localhost')
  return {
    name: url.pathname === '/community' ? 'community' : undefined,
    meta: url.pathname === '/me' ? { requiresAuth: true } : {},
    query: Object.fromEntries(url.searchParams),
  }
}
vi.mock('vue-router', () => ({
  useRouter: () => ({ replace, resolve }),
  useRoute: () => ({ query }),
}))

const { askTransfer } = vi.hoisted(() => ({ askTransfer: vi.fn<() => Promise<void>>() }))
vi.mock('@/features/risk-profile', () => ({ askGuestResultTransfer: askTransfer }))

/** 저장 선택이 끝나지 않은 채로 둔다. 돌려받은 함수를 부르면 끝난다 */
function holdTransfer() {
  let finish!: () => void
  askTransfer.mockReturnValueOnce(new Promise<void>((resolve) => (finish = resolve)))
  return () => finish()
}

const FAILED_MESSAGE = '카카오 로그인을 완료하지 못했어요. 다시 시도해 주세요'

function mountPage() {
  return mount(LoginPage, {
    global: {
      stubs: {
        AppLayout: { template: '<slot />' },
        LoginForm: {
          template:
            '<button data-test="login" @click="$emit(\'logged-in\')">로그인</button>' +
            '<button data-test="kakao" @click="$emit(\'kakao-start\')">카카오로 로그인</button>',
          emits: ['logged-in', 'kakao-start'],
        },
      },
    },
  })
}

const closeButton = (wrapper: ReturnType<typeof mountPage>) =>
  wrapper.findAll('button').find((button) => button.text() === '닫기')!

beforeEach(() => {
  askTransfer.mockReset().mockResolvedValue()
  sessionStorage.clear()
  replace.mockClear()
  delete query.returnTo
  delete query.error
  delete query.notice
})

it('비밀번호를 재설정하고 오면 새 비밀번호로 로그인하라고 안내한다 (MVP-A04)', () => {
  query.notice = 'password-reset'
  expect(mountPage().find('[role="status"]').text()).toBe('새 비밀번호로 로그인해 주세요')
})

it('notice가 없거나 모르는 값이면 안내하지 않는다', () => {
  expect(mountPage().find('[role="status"]').exists()).toBe(false)
  query.notice = 'unknown'
  expect(mountPage().find('[role="status"]').exists()).toBe(false)
})

it.each([
  [undefined, '/etfs'],
  ['/me', '/me'],
  ['/community?tab=following&page=2', '/community?tab=following&page=2'],
  ['/community', '/community'],
  ['/etfs/069500?tab=info', '/etfs/069500?tab=info'],
  ['/members/3', '/members/3'],
  ['/\\example.com', '/etfs'],
  ['/login', '/etfs'],
  ['//example.com/community', '/etfs'],
  ['https://example.com', '/etfs'],
])('로그인 성공 뒤 허용된 복귀 주소만 사용한다: %s', async (returnTo, destination) => {
  query.returnTo = returnTo
  const wrapper = mountPage()
  await wrapper.get('[data-test="login"]').trigger('click')
  await flushPromises()
  expect(replace).toHaveBeenLastCalledWith(destination)
  wrapper.unmount()
})

it('이메일 로그인 뒤 비회원 테스트 결과 저장 선택을 마치고 나서 돌아간다 (MVP-T12 보충)', async () => {
  query.returnTo = '/me'
  const finish = holdTransfer()
  const wrapper = mountPage()
  await wrapper.get('[data-test="login"]').trigger('click')
  await flushPromises()
  expect(askTransfer).toHaveBeenCalledOnce()
  expect(replace).not.toHaveBeenCalled()

  finish()
  await flushPromises()
  expect(replace).toHaveBeenLastCalledWith('/me')
})

it('저장 선택을 기다리는 동안 다른 화면으로 옮겨 갔으면 돌아가지 않는다', async () => {
  query.returnTo = '/me'
  const finish = holdTransfer()
  const wrapper = mountPage()
  await wrapper.get('[data-test="login"]').trigger('click')
  await flushPromises()

  wrapper.unmount()
  finish()
  await flushPromises()
  expect(replace).not.toHaveBeenCalled()
})

describe('카카오 로그인에 다녀온 로그인 화면', () => {
  it('취소로 돌아오면 안내 없이 돌아갈 곳을 되살린다', async () => {
    query.returnTo = '/me'
    const before = mountPage()
    await before.get('[data-test="kakao"]').trigger('click')
    before.unmount()

    // 카카오에서 돌아오면 앱이 새로 뜨고 주소에 returnTo가 없다
    delete query.returnTo
    const after = mountPage()

    expect(after.find('[role="alert"]').exists()).toBe(false)
    expect(replace).toHaveBeenLastCalledWith({ query: { returnTo: '/me' } })
  })

  it('로그인 화면을 닫으면 로그인하지 않고 원래 화면으로 간다', async () => {
    query.returnTo = '/community?page=2'
    const wrapper = mountPage()

    await closeButton(wrapper).trigger('click')

    expect(replace).toHaveBeenLastCalledWith('/community?page=2')
  })

  it('돌아갈 곳이 회원 전용 화면이면 닫기는 그 화면 대신 랜딩으로 간다', async () => {
    query.returnTo = '/me'
    const wrapper = mountPage()

    await closeButton(wrapper).trigger('click')

    expect(replace).toHaveBeenLastCalledWith('/')
  })

  it('돌아갈 곳이 커뮤니티 팔로잉 탭이면 닫기는 랜딩으로 간다', async () => {
    query.returnTo = '/community?tab=following&page=2'
    const wrapper = mountPage()

    await closeButton(wrapper).trigger('click')

    expect(replace).toHaveBeenLastCalledWith('/')
  })

  it('돌아갈 곳이 없으면 닫기는 랜딩으로 간다', async () => {
    const wrapper = mountPage()

    await closeButton(wrapper).trigger('click')

    expect(replace).toHaveBeenLastCalledWith('/')
  })

  it('실패하면 안내 문구를 보여주고 돌아갈 곳을 되살린다', () => {
    sessionStorage.setItem('etf-return-to', '/me')
    query.error = 'AUTH_OAUTH_FAILED'

    const wrapper = mountPage()

    expect(wrapper.get('[role="alert"]').text()).toBe(FAILED_MESSAGE)
    expect(replace).toHaveBeenLastCalledWith({
      query: { error: 'AUTH_OAUTH_FAILED', returnTo: '/me' },
    })
  })

  it('브라우저 뒤로 가기로 돌아오면 보관한 값을 남기지 않는다', () => {
    sessionStorage.setItem('etf-return-to', '/me')
    query.returnTo = '/community'

    mountPage()

    expect(sessionStorage.getItem('etf-return-to')).toBeNull()
    expect(replace).not.toHaveBeenCalled()
  })

  it('모르는 오류 값은 화면에 보여주지 않는다', () => {
    query.error = '<b>hello</b>'

    expect(mountPage().find('[role="alert"]').exists()).toBe(false)
  })
})
