import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createMemoryHistory, createRouter } from 'vue-router'
import { http, ApiError, configureAuth, NetworkError, syncQueriesWithAuth } from '@/shared/api'
import { useAuthStore } from '@/features/auth'
import { useToast } from '@/shared/composables/useToast'
import MyInfoPage from './MyInfoPage.vue'
let wrapper: VueWrapper
let queries: QueryClient
let router: ReturnType<typeof createRouter>
let stopSync: () => void
const EMAIL_MEMBER = {
  memberId: 7,
  nickname: '테스트회원',
  loginType: 'EMAIL',
  email: 'test@example.com',
  followerCount: 3,
  followingCount: 2,
}
const KAKAO_MEMBER = { ...EMAIL_MEMBER, loginType: 'KAKAO', email: null }
beforeEach(() => {
  setActivePinia(createPinia())
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  // 앱(main.ts)처럼 인증 세대가 바뀌면 이전 인증의 캐시를 정리한다
  const auth = useAuthStore()
  stopSync = syncQueriesWithAuth(queries, {
    generation: () => auth.generation,
    isLoggedIn: () => auth.isLoggedIn,
  })
})
const adapter = http.defaults.adapter
afterEach(() => {
  stopSync()
  configureAuth(null)
  http.defaults.adapter = adapter
  wrapper?.unmount()
  useToast().clear()
  queries.clear()
  vi.restoreAllMocks()
})
async function render() {
  const Blank = { template: '<div />' }
  router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: Blank },
      { path: '/community', component: Blank },
      { path: '/members/:memberId', component: Blank },
      { path: '/members/:memberId/followers', component: Blank },
      { path: '/members/:memberId/following', component: Blank },
      { path: '/me', component: MyInfoPage },
    ],
  })
  await router.push('/me')
  wrapper = mount(MyInfoPage, {
    global: { plugins: [router, [VueQueryPlugin, { queryClient: queries }]] },
  })
  await flushPromises()
}
async function withdraw() {
  await wrapper
    .findAll('button')
    .find((button) => button.text() === '탈퇴 안내 확인')!
    .trigger('click')
  await flushPromises()
  const input = document.querySelector('input')!
  input.value = 'secret123'
  input.dispatchEvent(new Event('input', { bubbles: true }))
  await flushPromises()
  document
    .querySelector('form')!
    .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  await flushPromises()
}
it('이메일 회원에게 닉네임, 로그인 방식, 이메일과 탈퇴 진입점을 보여준다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockResolvedValue({ data: EMAIL_MEMBER })
  await render()
  const info = wrapper.get('[aria-label="회원 정보"]')
  expect(info.text()).toContain('테스트회원')
  expect(info.text()).toContain('로그인 방식')
  expect(info.text()).toContain('이메일')
  expect(info.text()).toContain('test@example.com')
  expect(wrapper.text()).toContain('탈퇴 안내 확인')
})
it('카카오 회원에게 닉네임과 로그인 방식을 보여주고 이메일 줄은 두지 않는다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockResolvedValue({ data: KAKAO_MEMBER })
  await render()
  const info = wrapper.get('[aria-label="회원 정보"]')
  expect(info.text()).toContain('테스트회원')
  expect(info.text()).toContain('카카오')
  expect(info.findAll('dt').map((dt) => dt.text())).not.toContain('이메일')
})
it('내 팔로워·팔로잉 수를 보여주고 각 목록으로 이어 준다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockResolvedValue({ data: EMAIL_MEMBER })
  await render()
  const followers = wrapper.get('a[href="/members/7/followers"]')
  const following = wrapper.get('a[href="/members/7/following"]')
  expect(followers.text()).toContain('팔로워')
  expect(followers.text()).toContain('3')
  expect(following.text()).toContain('팔로잉')
  expect(following.text()).toContain('2')
})
it('내 회원 페이지 보기로 내 회원 페이지에 간다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockResolvedValue({ data: EMAIL_MEMBER })
  await render()
  expect(wrapper.get('a[href="/members/7"]').text()).toContain('내 회원 페이지 보기')
})
it('로그아웃을 누르면 서버 로그아웃을 부르고 비회원이 되어 메인 화면으로 간다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockResolvedValue({ data: EMAIL_MEMBER })
  const post = vi.spyOn(http, 'post').mockResolvedValue({ status: 204 })
  await render()
  await wrapper
    .findAll('button')
    .find((button) => button.text() === '로그아웃')!
    .trigger('click')
  await flushPromises()
  expect(post).toHaveBeenCalledWith('/api/v1/auth/logout', undefined, { skipAuthRefresh: true })
  expect(useAuthStore().isLoggedIn).toBe(false)
  expect(router.currentRoute.value.path).toBe('/')
})
it('로그아웃하고 메인 화면으로 가는 동안 로그인 안내를 띄우지 않는다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockResolvedValue({ data: EMAIL_MEMBER })
  vi.spyOn(http, 'post').mockResolvedValue({ status: 204 })
  await render()
  vi.spyOn(router, 'push').mockReturnValue(new Promise(() => {}))
  await wrapper
    .findAll('button')
    .find((button) => button.text() === '로그아웃')!
    .trigger('click')
  await flushPromises()
  expect(useAuthStore().isLoggedIn).toBe(false)
  expect(wrapper.text()).not.toContain('로그인이 필요해요')
})
it('로그아웃 중 세션이 바뀌어 이동 없이 끝나고 비회원으로 남으면 로그인 안내와 복귀 링크를 보여준다', async () => {
  const auth = useAuthStore()
  auth.setAccessToken('access')
  vi.spyOn(http, 'get').mockResolvedValue({ data: EMAIL_MEMBER })
  // 서버 로그아웃 응답 전에 다른 로그인이 들어와 useLogout이 이 로그인을 건드리지 않고 끝난다
  vi.spyOn(http, 'post').mockImplementation(async () => {
    auth.setAccessToken('other')
    return { status: 204 }
  })
  await render()
  await wrapper
    .findAll('button')
    .find((button) => button.text() === '로그아웃')!
    .trigger('click')
  await flushPromises()
  // 이어진 재발급이 실패해 이 탭은 비회원이 된다
  auth.clearAfterAuthFailure()
  await flushPromises()
  expect(router.currentRoute.value.path).toBe('/me')
  expect(wrapper.text()).toContain('로그인이 필요해요')
  expect(wrapper.find('a[href="/login?returnTo=%2Fme"]').exists()).toBe(true)
})
it('카카오 회원도 확인 버튼으로 탈퇴하고 메인 화면으로 간다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockResolvedValue({ data: KAKAO_MEMBER })
  const remove = vi.spyOn(http, 'delete').mockResolvedValue({ status: 204 })
  await render()
  expect(wrapper.text()).not.toContain('준비 중')
  await wrapper
    .findAll('button')
    .find((button) => button.text() === '탈퇴 안내 확인')!
    .trigger('click')
  await flushPromises()
  expect(document.querySelector('input')).toBeNull()
  document
    .querySelector('form')!
    .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  await flushPromises()
  expect(remove).toHaveBeenCalledTimes(1)
  expect(useAuthStore().isLoggedIn).toBe(false)
  expect(router.currentRoute.value.path).toBe('/')
})
it('닉네임을 바꾸면 내 정보의 닉네임이 새 닉네임으로 보인다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockImplementation(async (url) =>
    String(url).includes('nicknames/availability')
      ? { data: { available: true } }
      : { data: EMAIL_MEMBER },
  )
  vi.spyOn(http, 'patch').mockResolvedValue({ data: { ...EMAIL_MEMBER, nickname: '새닉네임' } })
  await render()

  await wrapper
    .findAll('button')
    .find((b) => b.text() === '닉네임 수정')!
    .trigger('click')
  await wrapper.find('input[name="nickname"]').setValue('새닉네임')
  // 입력이 멈추고 사용 가능 여부 확인이 끝나 저장할 수 있게 될 때까지 기다린다
  const save = () => wrapper.findAll('button').find((b) => b.text() === '저장')!
  await vi.waitFor(() => expect(save().attributes('disabled')).toBeUndefined(), { timeout: 2000 })
  await wrapper.find('form[aria-label="닉네임 수정"]').trigger('submit')
  await flushPromises()

  expect(wrapper.find('input[name="nickname"]').exists()).toBe(false)
  expect(wrapper.find('section[aria-label="회원 정보"] h2').text()).toBe('새닉네임')
})

it('조회 실패 시 재시도를 제공한다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockRejectedValue(new ApiError(503, 'UNKNOWN', []))
  await render()
  expect(wrapper.text()).toContain('내 정보를 불러오지 못했어요')
  expect(wrapper.text()).toContain('다시 시도')
})
it('내 정보 조회가 실패해도 로그아웃할 수 있다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockRejectedValue(new ApiError(503, 'UNKNOWN', []))
  const post = vi.spyOn(http, 'post').mockResolvedValue({ status: 204 })
  await render()
  await wrapper
    .findAll('button')
    .find((button) => button.text() === '로그아웃')!
    .trigger('click')
  await flushPromises()
  expect(post).toHaveBeenCalledWith('/api/v1/auth/logout', undefined, { skipAuthRefresh: true })
  expect(router.currentRoute.value.path).toBe('/')
})
it('탈퇴 성공 후 개인정보를 숨기고 완료 안내와 함께 메인 화면으로 간다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockResolvedValue({ data: EMAIL_MEMBER })
  vi.spyOn(http, 'delete').mockResolvedValue({ status: 204 })
  await render()
  const replace = vi.spyOn(router, 'replace')
  await wrapper
    .findAll('button')
    .find((button) => button.text() === '탈퇴 안내 확인')!
    .trigger('click')
  await flushPromises()
  const input = document.querySelector('input')!
  input.value = 'secret123'
  input.dispatchEvent(new Event('input', { bubbles: true }))
  await flushPromises()
  document
    .querySelector('form')!
    .dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }))
  await flushPromises()
  expect(wrapper.text()).not.toContain('test@example.com')
  expect(useAuthStore().isLoggedIn).toBe(false)
  expect(router.currentRoute.value.path).toBe('/')
  expect(useToast().toasts.value.map((toast) => toast.message)).toContain(
    '탈퇴가 완료됐어요. 그동안 함께해 주셔서 감사해요.',
  )
  // 내 정보 화면을 기록에서 바꿔 뒤로 가기로 돌아오지 않는다
  expect(replace).toHaveBeenCalledWith('/')
})
it('메인 화면으로 가는 동안 로그인 안내 대신 탈퇴 완료를 보여준다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get').mockResolvedValue({ data: EMAIL_MEMBER })
  vi.spyOn(http, 'delete').mockResolvedValue({ status: 204 })
  await render()
  vi.spyOn(router, 'replace').mockReturnValue(new Promise(() => {}))
  await withdraw()
  expect(wrapper.text()).toContain('탈퇴가 완료됐어요')
  expect(wrapper.text()).not.toContain('로그인이 필요해요')
})
it('탈퇴 중 재발급이 AUTH_REFRESH_INVALID로 실패하면 로그아웃하고 로그인 안내를 보여준다', async () => {
  const auth = useAuthStore()
  auth.setAccessToken('access')
  vi.spyOn(http, 'get').mockResolvedValue({ data: EMAIL_MEMBER })
  const remove = vi
    .spyOn(http, 'delete')
    .mockRejectedValue(new ApiError(401, 'AUTH_TOKEN_EXPIRED', []))
  vi.spyOn(auth, 'refresh').mockRejectedValue(new ApiError(401, 'AUTH_REFRESH_INVALID', []))
  await render()
  await withdraw()
  expect(remove).toHaveBeenCalledTimes(1)
  expect(auth.isLoggedIn).toBe(false)
  expect(wrapper.text()).toContain('로그인이 필요해요')
  expect(wrapper.text()).not.toContain('탈퇴가 완료됐어요')
  expect(wrapper.text()).not.toContain('test@example.com')
  // 세대 감시가 화면이 보던 조회는 비우고(reset) 나머지는 지운다. 내 정보 데이터가 남지 않아야 한다
  expect(
    queries.getQueriesData({ queryKey: ['my-info'] }).map(([, data]) => data),
  ).not.toContainEqual(expect.anything())
})
it('탈퇴 응답이 타임아웃됐는데 다시 조회가 AUTH_TOKEN_INVALID면 내 정보를 지우고 로그인 안내를 보여준다', async () => {
  // 실제 공통 인증 처리가 조회 응답에서 먼저 로그인을 정리하는 순서로 확인한다
  const auth = useAuthStore()
  auth.setAccessToken('access')
  configureAuth({
    getAccessToken: () => auth.accessToken,
    getGeneration: () => auth.generation,
    refresh: () => auth.refresh(),
    onAuthFailure: () => auth.clearAfterAuthFailure(),
  })
  let infoRequests = 0
  http.defaults.adapter = async (config) => {
    if (config.method === 'delete') throw { config, code: 'ECONNABORTED' }
    if (infoRequests++ === 0)
      return { data: EMAIL_MEMBER, status: 200, statusText: 'OK', headers: {}, config }
    throw { config, response: { status: 401, data: { code: 'AUTH_TOKEN_INVALID' } } }
  }
  await render()
  await withdraw()
  expect(auth.isLoggedIn).toBe(false)
  // 로그인 묶음만 끝난 경우와 구분할 수 없으므로 탈퇴 완료로 안내하지 않는다
  expect(wrapper.text()).toContain('로그인이 필요해요')
  expect(wrapper.text()).not.toContain('탈퇴가 완료됐어요')
  expect(wrapper.text()).not.toContain('test@example.com')
  // 세대 감시가 화면이 보던 조회는 비우고(reset) 나머지는 지운다. 내 정보 데이터가 남지 않아야 한다
  expect(
    queries.getQueriesData({ queryKey: ['my-info'] }).map(([, data]) => data),
  ).not.toContainEqual(expect.anything())
})
it('탈퇴 응답이 타임아웃됐는데 다시 조회가 MEMBER_NOT_FOUND면 탈퇴 완료를 보여준다', async () => {
  useAuthStore().setAccessToken('access')
  vi.spyOn(http, 'get')
    .mockResolvedValueOnce({ data: EMAIL_MEMBER })
    .mockRejectedValue(new ApiError(404, 'MEMBER_NOT_FOUND', []))
  vi.spyOn(http, 'delete').mockRejectedValue(new NetworkError('timeout'))
  await render()
  await withdraw()
  expect(useAuthStore().isLoggedIn).toBe(false)
  expect(wrapper.text()).toContain('탈퇴가 완료됐어요')
  expect(wrapper.text()).not.toContain('test@example.com')
})
it('탈퇴 응답이 타임아웃됐고 내 정보가 그대로 조회되면 로그인과 내 정보를 유지하고 다시 탈퇴할 수 있다', async () => {
  useAuthStore().setAccessToken('access')
  const get = vi.spyOn(http, 'get').mockResolvedValue({ data: EMAIL_MEMBER })
  const remove = vi.spyOn(http, 'delete').mockRejectedValueOnce(new NetworkError('timeout'))
  await render()
  await withdraw()
  expect(get).toHaveBeenCalledTimes(2)
  expect(useAuthStore().isLoggedIn).toBe(true)
  expect(wrapper.text()).toContain('test@example.com')
  expect(document.querySelector('[role="alert"]')?.textContent).toContain(
    '탈퇴를 완료하지 못했어요',
  )
  remove.mockResolvedValue({ status: 204 })
  await withdraw()
  expect(remove).toHaveBeenCalledTimes(2)
  expect(wrapper.text()).toContain('탈퇴가 완료됐어요')
})
