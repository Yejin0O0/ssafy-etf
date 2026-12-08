import { flushPromises, mount } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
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
  nickname: '�׽�Ʈȸ��',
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
      { path: '/login', component: { template: '<div>�α��� ȭ��</div>' } },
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
  return { wrapper, router }
}

describe('ȸ�� ������', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    vi.mocked(fetchMember).mockResolvedValue(member)
    vi.mocked(fetchMemberPosts).mockResolvedValue({
      items: [],
      page: { number: 0, size: 10, totalCount: 0, hasNext: false },
    })
  })

  it('URL�� 2�������� API�� 1�������� �ٲٰ� �� �� ����� ǥ���Ѵ�', async () => {
    const { wrapper } = await setup('/members/2?page=2')
    expect(fetchMemberPosts).toHaveBeenCalledWith(2, 1)
    expect(wrapper.text()).toContain('���� �� ���� �����')
    expect(wrapper.text()).not.toContain('�̸���')
    wrapper.unmount()
  })

  it('���� ������ ���¸� �����ϰ� ���� ������ ���� ���¸� �����Ѵ�', async () => {
    let resolve!: (value: { following: boolean; followerCount: number }) => void
    vi.mocked(changeFollow).mockReturnValue(
      new Promise((done) => {
        resolve = done
      }),
    )
    const { wrapper } = await setup()
    const button = wrapper.findAll('button').find((item) => item.text() === '�ȷο�')!
    await button.trigger('click')
    expect(button.attributes('disabled')).toBeDefined()
    expect(wrapper.text()).toContain('�ȷο� 3')
    resolve({ following: true, followerCount: 12 })
    await flushPromises()
    expect(wrapper.text()).toContain('�ȷο� 12')
    expect(button.text()).toBe('�ȷ���')
    vi.mocked(changeFollow).mockResolvedValue({ following: false, followerCount: 11 })
    await button.trigger('click')
    await flushPromises()
    expect(changeFollow).toHaveBeenLastCalledWith(2, false)
    expect(wrapper.text()).toContain('�ȷο� 11')
    expect(button.text()).toBe('�ȷο�')
    wrapper.unmount()
  })

  it('��û ���д� ���� ���¿� ���� �����Ѵ�', async () => {
    vi.mocked(changeFollow).mockRejectedValue(new Error('test failure'))
    const { wrapper } = await setup()
    await wrapper
      .findAll('button')
      .find((item) => item.text() === '�ȷο�')!
      .trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('�ȷο� 3')
    expect(wrapper.text()).toContain('��� �� �ٽ� �õ��� �ּ���')
    expect(wrapper.findAll('button').some((item) => item.text() === '�ȷο�')).toBe(true)
    wrapper.unmount()
  })

  it('��ū ��߱� �߿��� �ȷο� ������ ���� ȭ�鿡 �ݿ��ȴ�', async () => {
    let resolve!: (value: { following: boolean; followerCount: number }) => void
    vi.mocked(changeFollow).mockReturnValue(
      new Promise((done) => {
        resolve = done
      }),
    )
    const { wrapper } = await setup()
    await wrapper
      .findAll('button')
      .find((item) => item.text() === '�ȷο�')!
      .trigger('click')
    // refresh�� ���� �α��� ���뿡�� Access ��ū�� ��ü�Ѵ�.
    useAuthStore().accessToken = 'refreshed-access'
    await flushPromises()
    resolve({ following: true, followerCount: 12 })
    await flushPromises()
    expect(wrapper.text()).toContain('�ȷο� 12')
    expect(wrapper.findAll('button').some((item) => item.text() === '�ȷ���')).toBe(true)
    expect(fetchMember).toHaveBeenCalledTimes(1)
    wrapper.unmount()
  })

  it('�ٸ� �α��� ����� �ٲ�� ���� �ȷο� ������ �� ȸ�� ���¿� ���� �ʴ´�', async () => {
    let resolve!: (value: { following: boolean; followerCount: number }) => void
    vi.mocked(changeFollow).mockReturnValue(
      new Promise((done) => {
        resolve = done
      }),
    )
    const { wrapper } = await setup()
    await wrapper
      .findAll('button')
      .find((item) => item.text() === '�ȷο�')!
      .trigger('click')
    vi.mocked(fetchMember).mockResolvedValue({ ...member, followerCount: 8 })
    useAuthStore().setAccessToken('another-member-access')
    await flushPromises()
    resolve({ following: true, followerCount: 12 })
    await flushPromises()
    expect(wrapper.text()).toContain('�ȷο� 8')
    expect(wrapper.findAll('button').some((item) => item.text() === '�ȷο�')).toBe(true)
    wrapper.unmount()
  })

  it('��ȸ���� �α��� �ȳ� �� ���� ��θ� �����ϰ� �ȷο츦 ��û���� �ʴ´�', async () => {
    vi.mocked(fetchMember).mockResolvedValue({ ...member, following: null })
    const { wrapper, router } = await setup('/members/2?page=2', false)
    await wrapper
      .findAll('button')
      .find((item) => item.text() === '�ȷο�')!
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

  it('���� ȸ���� �ȳ��� ǥ���ϰ� �� ����� ��û���� �ʴ´�', async () => {
    vi.mocked(fetchMember).mockRejectedValue(new ApiError(404, 'MEMBER_NOT_FOUND', []))
    const { wrapper } = await setup()
    expect(wrapper.text()).toContain('ã�� �� ���� ȸ���̿���')
    expect(fetchMemberPosts).not.toHaveBeenCalled()
    wrapper.unmount()
  })

  it('���ڰ� �ƴ� ȸ�� ID�� ��û���� �ʴ´�', async () => {
    const { wrapper } = await setup('/members/abc')
    expect(wrapper.text()).toContain('ã�� �� ���� ȸ���̿���')
    expect(fetchMember).not.toHaveBeenCalled()
    wrapper.unmount()
  })
})
