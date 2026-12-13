import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter } from 'vue-router'
import { useAuthStore } from '@/features/auth'
import { http } from '@/shared/api'
import CommunityPage from './CommunityPage.vue'
import LoginPage from './LoginPage.vue'

let wrapper: VueWrapper
let queries: QueryClient
beforeEach(() => {
  setActivePinia(createPinia())
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
})
afterEach(() => {
  wrapper?.unmount()
  queries.clear()
  vi.restoreAllMocks()
})

const post = (id: number) => ({
  id,
  title: `테스트글${id}`,
  authorNickname: '테스트회원',
  characterType: null,
  createdAt: '2026-12-08T09:00:00+09:00',
  commentCount: 0,
  etfTicker: null,
  etfIsDelisted: null,
})
const allPosts = {
  items: [post(1)],
  page: { number: 0, size: 10, hasNext: false, totalCount: 1 },
}
const followingPosts = (followingCount: number, totalCount: number) => ({
  items: totalCount > 0 ? [post(2)] : [],
  page: { number: 0, size: 10, hasNext: false, totalCount },
  followingCount,
})

function mockApi(following = followingPosts(1, 1)) {
  return vi.spyOn(http, 'get').mockImplementation(async (url: string) => {
    if (url.endsWith('/posts/following')) return { data: following }
    return { data: allPosts }
  })
}

async function render(path: string) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: { template: '<div />' } },
      { path: '/community', component: CommunityPage },
      { path: '/login', component: { template: '<div>로그인 화면</div>' } },
      { path: '/community/new', component: { template: '<div>글쓰기 화면</div>' } },
    ],
  })
  await router.push('/')
  await router.push(path)
  wrapper = mount(
    { template: '<RouterView />' },
    { global: { plugins: [router, [VueQueryPlugin, { queryClient: queries }]] } },
  )
  await flushPromises()
  return router
}

const TABS = '[role="tablist"][aria-label="게시글 탭"]'
const tabs = () => wrapper.findAll(`${TABS} [role="tab"]`).map((tab) => tab.text())

describe('커뮤니티 목록 탭', () => {
  it('비회원에게는 팔로잉 탭이 보이지 않는다', async () => {
    mockApi()
    await render('/community')
    expect(tabs()).toEqual(['전체'])
  })

  it('회원에게는 전체·팔로잉 탭이 보이고 기본은 전체다', async () => {
    useAuthStore().setAccessToken('access')
    mockApi()
    await render('/community')
    expect(tabs()).toEqual(['전체', '팔로잉'])
    expect(wrapper.get(`${TABS} [aria-selected="true"]`).text()).toBe('전체')
  })

  it('팔로잉 탭을 누르면 1페이지의 팔로잉 탭으로 간다', async () => {
    useAuthStore().setAccessToken('access')
    mockApi()
    const router = await render('/community?page=3')
    await wrapper.findAll(`${TABS} [role="tab"]`)[1]!.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/community?tab=following')
  })

  it('비회원이 팔로잉 탭 주소로 들어오면 같은 주소를 돌아갈 곳으로 로그인 화면에 가고, 뒤로 가면 전체 탭이다', async () => {
    const get = mockApi()
    const router = await render('/community?tab=following&page=2')
    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.returnTo).toBe('/community?tab=following&page=2')
    expect(get).not.toHaveBeenCalledWith('/api/v1/posts/following', expect.anything())

    router.back()
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/community')
  })

  it('팔로우한 회원이 없으면 팔로우한 회원이 없어요를 보여준다', async () => {
    useAuthStore().setAccessToken('access')
    mockApi(followingPosts(0, 0))
    await render('/community?tab=following')
    expect(wrapper.text()).toContain('팔로우한 회원이 없어요')
  })

  it('팔로우한 회원은 있는데 글이 없으면 아직 글이 없어요를 보여준다', async () => {
    useAuthStore().setAccessToken('access')
    mockApi(followingPosts(2, 0))
    await render('/community?tab=following')
    expect(wrapper.text()).toContain('아직 글이 없어요')
    expect(wrapper.text()).not.toContain('팔로우한 회원이 없어요')
  })

  it('팔로잉 탭 2페이지는 API를 page=1, size=10으로 부르고 페이지 번호에 탭을 유지한다', async () => {
    useAuthStore().setAccessToken('access')
    const get = mockApi({
      items: [post(11)],
      page: { number: 1, size: 10, hasNext: false, totalCount: 11 },
      followingCount: 1,
    })
    const router = await render('/community?tab=following&page=2')
    expect(get).toHaveBeenCalledWith('/api/v1/posts/following', {
      params: { page: 1, size: 10 },
    })
    expect(wrapper.text()).toContain('테스트글11')
    await wrapper.get('nav[aria-label="페이지 번호"]').findAll('button')[0]!.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.query).toEqual({ tab: 'following', page: '1' })
  })

  it('전체 탭은 회원이어도 게시글 목록 API를 부르고 팔로잉 API는 부르지 않는다', async () => {
    useAuthStore().setAccessToken('access')
    const get = mockApi()
    await render('/community')
    expect(get).toHaveBeenCalledWith('/api/v1/posts', { params: { page: 0, size: 10 } })
    expect(get).not.toHaveBeenCalledWith('/api/v1/posts/following', expect.anything())
    expect(wrapper.text()).toContain('테스트글1')
  })

  it('팔로잉 탭을 떠나면 팔로잉 목록 캐시를 버려 돌아왔을 때 예전 목록을 먼저 그리지 않는다', async () => {
    useAuthStore().setAccessToken('access')
    mockApi()
    await render('/community?tab=following')
    expect(
      queries.getQueryCache().findAll({ queryKey: ['community', 'list', 'following'] }),
    ).toHaveLength(1)
    wrapper.unmount()
    await new Promise((resolve) => setTimeout(resolve, 0))
    expect(
      queries.getQueryCache().findAll({ queryKey: ['community', 'list', 'following'] }),
    ).toHaveLength(0)
  })

  it('팔로잉 탭에서 전체 탭으로 바꾸면 팔로잉 목록 데이터를 캐시에서 버린다', async () => {
    useAuthStore().setAccessToken('access')
    mockApi()
    await render('/community?tab=following')
    expect(
      queries.getQueryCache().findAll({ queryKey: ['community', 'list', 'following'] }),
    ).toHaveLength(1)
    await wrapper.findAll(`${TABS} [role="tab"]`)[0]!.trigger('click')
    await flushPromises()
    const cached = queries
      .getQueryCache()
      .findAll({ queryKey: ['community', 'list', 'following'] })
      .map((query) => query.state.data)
    expect(cached.filter((data) => data !== undefined)).toEqual([])
  })

  it('비회원이 팔로잉 탭 주소에서 로그인하면 같은 탭·같은 페이지로 돌아온다', async () => {
    const get = mockApi({
      items: [post(11)],
      page: { number: 1, size: 10, hasNext: false, totalCount: 11 },
      followingCount: 1,
    })
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/', component: { template: '<div />' } },
        { path: '/community', component: CommunityPage },
        { path: '/login', component: LoginPage },
      ],
    })
    await router.push('/community?tab=following&page=2')
    wrapper = mount(
      { template: '<RouterView />' },
      {
        global: {
          plugins: [router, [VueQueryPlugin, { queryClient: queries }]],
          stubs: {
            LoginForm: {
              template: `<button type="button" data-test="login" @click="$emit('logged-in')">로그인</button>`,
              emits: ['logged-in'],
            },
          },
        },
      },
    )
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/login')

    useAuthStore().setAccessToken('access')
    await wrapper.get('[data-test="login"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/community?tab=following&page=2')
    expect(get).toHaveBeenCalledWith('/api/v1/posts/following', { params: { page: 1, size: 10 } })
    expect(wrapper.text()).toContain('테스트글11')
  })
})

describe('글쓰기 버튼 (MVP-C03)', () => {
  const writeButton = () => wrapper.findAll('button, a').find((el) => el.text() === '글쓰기')!
  const dialogButton = (label: string) =>
    [...document.body.querySelectorAll<HTMLButtonElement>('[role="dialog"] button')].find(
      (el) => el.textContent?.trim() === label,
    )!

  afterEach(() => {
    document.body.innerHTML = ''
  })

  it('비회원이 누르면 글쓰기 화면에 들르지 않고 로그인 안내를 띄운다', async () => {
    mockApi()
    const router = await render('/community?page=2')
    await writeButton().trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.fullPath).toBe('/community?page=2')
    expect(document.body.textContent).toContain('로그인이 필요해요')
  })

  it('안내에서 로그인을 누르면 보던 목록을 돌아갈 곳으로 로그인 화면에 간다', async () => {
    mockApi()
    const router = await render('/community?page=2')
    await writeButton().trigger('click')
    await flushPromises()
    dialogButton('로그인').click()
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.returnTo).toBe('/community?page=2')
  })

  it('새로고침 뒤 로그인 복원 중에 누르면 복원을 기다렸다가 회원이면 안내 없이 글쓰기 화면으로 간다', async () => {
    mockApi()
    const router = await render('/community')
    const auth = useAuthStore()
    let finish!: () => void
    vi.spyOn(auth, 'whenRestored').mockReturnValue(
      new Promise<void>((resolve) => {
        finish = () => {
          auth.setAccessToken('restored')
          resolve()
        }
      }),
    )
    await writeButton().trigger('click')
    await flushPromises()
    expect(document.body.textContent).not.toContain('로그인이 필요해요')
    finish()
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/community/new')
  })

  it('복원을 기다리는 동안 다른 화면으로 떠나면 복원이 끝나도 글쓰기 화면으로 옮기지 않는다', async () => {
    mockApi()
    const router = await render('/community')
    const auth = useAuthStore()
    let finish!: () => void
    vi.spyOn(auth, 'whenRestored').mockReturnValue(
      new Promise<void>((resolve) => {
        finish = () => {
          auth.setAccessToken('restored')
          resolve()
        }
      }),
    )
    await writeButton().trigger('click')
    await router.push('/')
    finish()
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/')
  })

  it('회원이 누르면 글쓰기 화면으로 간다', async () => {
    useAuthStore().setAccessToken('access')
    mockApi()
    const router = await render('/community')
    await writeButton().trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/community/new')
  })
})
