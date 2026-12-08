import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter } from 'vue-router'
import { ApiError, http } from '@/shared/api'
import FollowListPage from './FollowListPage.vue'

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

const member = {
  memberId: 2,
  nickname: '테스트회원',
  profileType: null,
  followerCount: 21,
  followingCount: 0,
  following: null,
}
const rows = (count: number) =>
  Array.from({ length: count }, (_, i) => ({
    memberId: 100 + i,
    nickname: `팔로워${i}`,
    profileType: null,
  }))

async function render(path: string) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      {
        path: '/members/:memberId/followers',
        component: FollowListPage,
        props: { kind: 'followers' },
      },
      {
        path: '/members/:memberId/following',
        component: FollowListPage,
        props: { kind: 'following' },
      },
      { path: '/members/:memberId', component: { template: '<div />' } },
    ],
  })
  await router.push(path)
  wrapper = mount(
    { template: '<RouterView />' },
    { global: { plugins: [router, [VueQueryPlugin, { queryClient: queries }]] } },
  )
  await flushPromises()
  return router
}

describe('팔로워·팔로잉 목록 화면', () => {
  it('팔로워 21명이면 1페이지에 20명과 페이지 번호 2개를 보여준다', async () => {
    const get = vi.spyOn(http, 'get').mockImplementation(async (url: string) => {
      if (url.endsWith('/followers')) {
        return {
          data: { items: rows(20), page: { number: 0, size: 20, hasNext: true, totalCount: 21 } },
        }
      }
      return { data: member }
    })
    await render('/members/2/followers')
    expect(wrapper.text()).toContain('테스트회원')
    expect(wrapper.findAll('ul[aria-label="회원 목록"] > li')).toHaveLength(20)
    expect(
      wrapper
        .get('nav[aria-label="페이지 번호"]')
        .findAll('button')
        .map((b) => b.text()),
    ).toEqual(['1', '2'])
    expect(get).toHaveBeenCalledWith('/api/v1/members/2/followers', {
      params: { page: 0, size: 20 },
    })
  })

  it('?page=2로 들어오면 두 번째 페이지를 요청한다', async () => {
    const get = vi.spyOn(http, 'get').mockImplementation(async (url: string) => {
      if (url.endsWith('/followers')) {
        return {
          data: { items: rows(1), page: { number: 1, size: 20, hasNext: false, totalCount: 21 } },
        }
      }
      return { data: member }
    })
    await render('/members/2/followers?page=2')
    expect(wrapper.findAll('ul[aria-label="회원 목록"] > li')).toHaveLength(1)
    expect(get).toHaveBeenCalledWith('/api/v1/members/2/followers', {
      params: { page: 1, size: 20 },
    })
  })

  it('팔로잉 주소는 팔로잉 목록을 요청하고 팔로워 목록으로 전환하는 링크가 있다', async () => {
    const get = vi.spyOn(http, 'get').mockImplementation(async (url: string) => {
      if (url.endsWith('/following')) {
        return { data: { items: [], page: { number: 0, size: 20, hasNext: false, totalCount: 0 } } }
      }
      return { data: member }
    })
    await render('/members/2/following')
    expect(get).toHaveBeenCalledWith('/api/v1/members/2/following', {
      params: { page: 0, size: 20 },
    })
    expect(wrapper.text()).toContain('아직 팔로우한 회원이 없어요')
    expect(wrapper.find('a[href="/members/2/followers"]').exists()).toBe(true)
  })

  it('회원 조회가 서버 오류로 실패하면 목록 대신 다시 시도를 보여준다', async () => {
    vi.spyOn(http, 'get').mockImplementation(async (url: string) => {
      if (url.endsWith('/followers')) {
        return {
          data: { items: rows(1), page: { number: 0, size: 20, hasNext: false, totalCount: 1 } },
        }
      }
      throw new ApiError(503, 'UNKNOWN', [])
    })
    await render('/members/2/followers')
    expect(wrapper.find('ul[aria-label="회원 목록"]').exists()).toBe(false)
    expect(wrapper.text()).toContain('다시 시도')
  })

  it('없거나 탈퇴한 회원이면 찾을 수 없는 회원이에요를 보여준다', async () => {
    const get = vi.spyOn(http, 'get').mockRejectedValue(new ApiError(404, 'MEMBER_NOT_FOUND', []))
    await render('/members/99/followers')
    expect(wrapper.text()).toContain('찾을 수 없는 회원이에요')
    // 회원을 확인한 뒤에 목록을 요청하므로 없는 회원에게는 목록 요청을 보내지 않는다
    expect(get).toHaveBeenCalledTimes(1)
    expect(get).toHaveBeenCalledWith('/api/v1/members/99')
  })
})
