import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { useAuthStore } from '@/features/auth'
import { deleteInterestEtf, fetchInterestEtfs, putInterestEtf } from '../api/interestEtfApi'
import EtfInterestHeart from './EtfInterestHeart.vue'

vi.mock('../api/interestEtfApi', () => ({
  fetchInterestEtfs: vi.fn<typeof fetchInterestEtfs>(),
  putInterestEtf: vi.fn<typeof putInterestEtf>(),
  deleteInterestEtf: vi.fn<typeof deleteInterestEtf>(),
}))
vi.mock('@/shared/composables/useToast', () => ({
  useToast: () => ({ show: vi.fn<(message: string) => number>() }),
}))

let wrapper: VueWrapper | undefined
afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  document.body.innerHTML = ''
})

async function setup({ loggedIn = true } = {}) {
  const pinia = createPinia()
  setActivePinia(pinia)
  if (loggedIn) useAuthStore().setAccessToken('test-access')
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/etf/:ticker', component: { template: '<div />' } },
      { path: '/login', component: { template: '<div />' } },
    ],
  })
  await router.push('/etf/000000?from=list')
  await router.isReady()
  const push = vi.spyOn(router, 'push')
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  wrapper = mount(EtfInterestHeart, {
    props: { ticker: '000000' },
    attachTo: document.body,
    global: { plugins: [pinia, router, [VueQueryPlugin, { queryClient }]] },
  })
  await flushPromises()
  return { wrapper, push }
}

const heart = (w: VueWrapper) => w.get<HTMLButtonElement>('button[aria-label="관심 ETF 찜"]')
const dialogButton = (label: string) =>
  [...document.querySelectorAll('button')].find((b) => b.textContent?.trim() === label)!

describe('EtfInterestHeart', () => {
  beforeEach(() => {
    vi.resetAllMocks()
    vi.mocked(fetchInterestEtfs).mockResolvedValue({ items: [], baseDate: null })
  })

  it('누르면 응답 전에 aria-pressed가 true가 된다', async () => {
    vi.mocked(putInterestEtf).mockReturnValue(new Promise(() => {}))
    const { wrapper: w } = await setup()
    expect(heart(w).attributes('aria-pressed')).toBe('false')

    await heart(w).trigger('click')

    expect(heart(w).attributes('aria-pressed')).toBe('true')
  })

  it('관심 목록을 받기 전에는 하트를 누를 수 없다', async () => {
    vi.mocked(fetchInterestEtfs).mockReturnValue(new Promise(() => {}))
    const { wrapper: w } = await setup()

    expect(heart(w).element.disabled).toBe(true)
  })

  it('비회원이 누르면 요청 없이 관심 ETF 로그인 안내가 뜨고, [취소]하면 그대로다', async () => {
    const { wrapper: w, push } = await setup({ loggedIn: false })

    await heart(w).trigger('click')
    await flushPromises()

    expect(document.body.textContent).toContain('로그인하면 관심 ETF에 담을 수 있어요.')
    dialogButton('취소').click()
    await flushPromises()
    expect(document.body.textContent).not.toContain('로그인하면 관심 ETF에 담을 수 있어요.')
    expect(heart(w).attributes('aria-pressed')).toBe('false')
    expect(putInterestEtf).not.toHaveBeenCalled()
    expect(push).not.toHaveBeenCalled()
  })

  it('[로그인]은 지금 상세 주소를 돌아올 곳으로 넘겨 로그인 화면에 간다', async () => {
    const { wrapper: w, push } = await setup({ loggedIn: false })

    await heart(w).trigger('click')
    await flushPromises()
    dialogButton('로그인').click()
    await flushPromises()

    expect(push).toHaveBeenCalledWith(expect.stringContaining('/login'))
    const target = String(push.mock.calls[0]![0])
    expect(decodeURIComponent(target)).toContain('/etf/000000?from=list')
    expect(putInterestEtf).not.toHaveBeenCalled()
  })
})
