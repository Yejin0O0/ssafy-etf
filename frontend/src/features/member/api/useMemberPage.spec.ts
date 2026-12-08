import { flushPromises, mount } from '@vue/test-utils'
import { onlineManager, QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useAuthStore } from '@/features/auth'
import { ApiError } from '@/shared/api'
import MemberPage from '../../../pages/MemberPage.vue'
import { changeFollow, fetchMember, fetchMemberPosts } from './memberApi'

vi.mock('./memberApi', () => ({
  fetchMember: vi.fn<typeof fetchMember>(),
  fetchMemberPosts: vi.fn<typeof fetchMemberPosts>(),
  changeFollow: vi.fn<typeof changeFollow>(),
}))

const member = {
  memberId: 2,
  nickname: '테스트회원',
  profileType: null,
  followerCount: 3,
  followingCount: 4,
  following: false,
}

async function setup(path = '/members/2', loggedIn = true) {
  const pinia = createPinia()
  setActivePinia(pinia)
  if (loggedIn) useAuthStore().setAccessToken('test-access')
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/members/:memberId', component: MemberPage },
      { path: '/login', component: { template: '<div>로그인 화면</div>' } },
    ],
  })
  await router.push(path)
  await router.isReady()
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false }, mutations: { retry: false } },
  })
  const wrapper = mount(MemberPage, {
    global: {
      plugins: [pinia, router, [VueQueryPlugin, { queryClient }]],
      stubs: { AppLayout: { template: '<div><slot /></div>' } },
    },
  })
  await flushPromises()
  return { wrapper, router, queryClient }
}

describe('회원 페이지', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    vi.mocked(fetchMember).mockResolvedValue(member)
    vi.mocked(fetchMemberPosts).mockResolvedValue({
      items: [],
      page: { number: 0, size: 10, totalCount: 0, hasNext: false },
    })
  })

  it('URL의 2페이지를 API의 1페이지로 바꾸고 빈 글 목록을 표시한다', async () => {
    const { wrapper } = await setup('/members/2?page=2')
    expect(fetchMemberPosts).toHaveBeenCalledWith(2, 1)
    expect(wrapper.text()).toContain('아직 쓴 글이 없어요')
    expect(wrapper.text()).not.toContain('이메일')
    wrapper.unmount()
  })

  it('응답 전에는 상태를 유지하고 성공 응답의 수와 상태를 적용한다', async () => {
    let resolve!: (value: { following: boolean; followerCount: number }) => void
    vi.mocked(changeFollow).mockReturnValue(
      new Promise((done) => {
        resolve = done
      }),
    )
    const { wrapper } = await setup()
    const button = wrapper.findAll('button').find((item) => item.text() === '팔로우')!
    await button.trigger('click')
    expect(button.attributes('disabled')).toBeDefined()
    expect(wrapper.text()).toContain('팔로워 3')
    resolve({ following: true, followerCount: 12 })
    await flushPromises()
    expect(wrapper.text()).toContain('팔로워 12')
    expect(button.text()).toBe('팔로잉')
    vi.mocked(changeFollow).mockResolvedValue({ following: false, followerCount: 11 })
    await button.trigger('click')
    await flushPromises()
    expect(changeFollow).toHaveBeenLastCalledWith(2, false)
    expect(wrapper.text()).toContain('팔로워 11')
    expect(button.text()).toBe('팔로우')
    wrapper.unmount()
  })

  it('팔로우 중에 시작된 재조회가 늦게 도착해도 성공 응답을 덮지 않는다', async () => {
    let resolveFollow!: (value: { following: boolean; followerCount: number }) => void
    vi.mocked(changeFollow).mockReturnValue(
      new Promise((done) => {
        resolveFollow = done
      }),
    )
    const { wrapper, queryClient } = await setup()
    await wrapper
      .findAll('button')
      .find((item) => item.text() === '팔로우')!
      .trigger('click')
    let resolveStale!: (value: typeof member) => void
    vi.mocked(fetchMember).mockReturnValue(
      new Promise((done) => {
        resolveStale = done
      }),
    )
    // 창 포커스 재조회처럼 팔로우 요청 중에 새 조회가 시작된다.
    void queryClient.refetchQueries({ queryKey: ['member', 2, 'info'] })
    await flushPromises()
    resolveFollow({ following: true, followerCount: 12 })
    await flushPromises()
    resolveStale(member)
    await flushPromises()
    expect(wrapper.text()).toContain('팔로워 12')
    expect(wrapper.findAll('button').some((item) => item.text() === '팔로잉')).toBe(true)
    wrapper.unmount()
  })

  it('오프라인이어도 팔로우 요청을 멈춰 두지 않고 바로 보낸다', async () => {
    vi.mocked(changeFollow).mockRejectedValue(new Error('offline'))
    const { wrapper } = await setup()
    onlineManager.setOnline(false)
    try {
      await wrapper
        .findAll('button')
        .find((item) => item.text() === '팔로우')!
        .trigger('click')
      await flushPromises()
      expect(changeFollow).toHaveBeenCalledWith(2, true)
      expect(wrapper.text()).toContain('잠시 후 다시 시도해 주세요')
    } finally {
      onlineManager.setOnline(true)
      wrapper.unmount()
    }
  })

  it('요청 실패는 기존 상태와 수를 유지한다', async () => {
    vi.mocked(changeFollow).mockRejectedValue(new Error('test failure'))
    const { wrapper } = await setup()
    await wrapper
      .findAll('button')
      .find((item) => item.text() === '팔로우')!
      .trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('팔로워 3')
    expect(wrapper.text()).toContain('잠시 후 다시 시도해 주세요')
    expect(wrapper.findAll('button').some((item) => item.text() === '팔로우')).toBe(true)
    wrapper.unmount()
  })

  it('토큰 재발급 중에도 팔로우 응답이 현재 화면에 반영된다', async () => {
    let resolve!: (value: { following: boolean; followerCount: number }) => void
    vi.mocked(changeFollow).mockReturnValue(
      new Promise((done) => {
        resolve = done
      }),
    )
    const { wrapper } = await setup()
    await wrapper
      .findAll('button')
      .find((item) => item.text() === '팔로우')!
      .trigger('click')
    // refresh는 같은 로그인 세대에서 Access 토큰만 교체한다.
    useAuthStore().accessToken = 'refreshed-access'
    await flushPromises()
    resolve({ following: true, followerCount: 12 })
    await flushPromises()
    expect(wrapper.text()).toContain('팔로워 12')
    expect(wrapper.findAll('button').some((item) => item.text() === '팔로잉')).toBe(true)
    expect(fetchMember).toHaveBeenCalledTimes(1)
    wrapper.unmount()
  })

  it('다른 로그인 세대로 바뀌면 이전 팔로우 응답을 새 회원 상태에 섞지 않는다', async () => {
    let resolve!: (value: { following: boolean; followerCount: number }) => void
    vi.mocked(changeFollow).mockReturnValue(
      new Promise((done) => {
        resolve = done
      }),
    )
    const { wrapper } = await setup()
    await wrapper
      .findAll('button')
      .find((item) => item.text() === '팔로우')!
      .trigger('click')
    vi.mocked(fetchMember).mockResolvedValue({ ...member, followerCount: 8 })
    useAuthStore().setAccessToken('another-member-access')
    await flushPromises()
    resolve({ following: true, followerCount: 12 })
    await flushPromises()
    expect(wrapper.text()).toContain('팔로워 8')
    expect(wrapper.findAll('button').some((item) => item.text() === '팔로우')).toBe(true)
    wrapper.unmount()
  })

  it('비회원은 로그인 안내 후 현재 경로를 전달하고 팔로우를 요청하지 않는다', async () => {
    vi.mocked(fetchMember).mockResolvedValue({ ...member, following: null })
    const { wrapper, router } = await setup('/members/2?page=2', false)
    await wrapper
      .findAll('button')
      .find((item) => item.text() === '팔로우')!
      .trigger('click')
    await flushPromises()
    const login = document.body.querySelector(
      '[role="dialog"] button:last-child',
    ) as HTMLButtonElement
    login.click()
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.returnTo).toBe('/members/2?page=2')
    expect(changeFollow).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('없는 회원은 안내를 표시하고 글 목록을 요청하지 않는다', async () => {
    vi.mocked(fetchMember).mockRejectedValue(new ApiError(404, 'MEMBER_NOT_FOUND', []))
    const { wrapper } = await setup()
    expect(wrapper.text()).toContain('찾을 수 없는 회원이에요')
    expect(fetchMemberPosts).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('숫자가 아닌 회원 ID는 요청하지 않는다', async () => {
    const { wrapper } = await setup('/members/abc')
    expect(wrapper.text()).toContain('찾을 수 없는 회원이에요')
    expect(fetchMember).not.toHaveBeenCalled()
    wrapper.unmount()
  })
})
