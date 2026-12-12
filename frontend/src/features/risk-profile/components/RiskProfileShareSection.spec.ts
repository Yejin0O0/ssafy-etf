import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import { useToast } from '@/shared/composables/useToast'
import { recordRiskProfileEvent } from '../api/riskProfileEvents'
import type { RiskProfileEventRequest, RiskProfileResult } from '../types'
import RiskProfileShareSection from './RiskProfileShareSection.vue'

const RESULT: RiskProfileResult = {
  resultId: '00000000-0000-4000-8000-0000000000aa',
  profileType: 'S-T-I',
  investmentPeriod: '1~3년',
  interestTopic: '반도체',
  riskLimit: 3,
  questionVersion: 1,
  axes: [],
}
const ORIGIN = window.location.origin

vi.mock('../api/riskProfileEvents', () => ({
  recordRiskProfileEvent: vi.fn<(body: RiskProfileEventRequest) => Promise<void>>(() =>
    Promise.resolve(),
  ),
}))
const recorded = () => vi.mocked(recordRiskProfileEvent).mock.calls.map((c) => c[0])

let wrapper: VueWrapper

let router: Router

function mountSection() {
  router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/:p(.*)*', component: {} }],
  })
  wrapper = mount(RiskProfileShareSection, {
    props: { result: RESULT },
    global: { plugins: [router] },
  })
}

function stubClipboard(writeText = vi.fn<(text: string) => Promise<void>>().mockResolvedValue()) {
  vi.stubGlobal('navigator', { ...navigator, clipboard: { writeText } })
  return writeText
}

const toastMessages = () => useToast().toasts.value.map((t) => t.message)

afterEach(() => {
  wrapper?.unmount()
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
  useToast().clear()
  vi.mocked(recordRiskProfileEvent).mockClear()
})

describe('결과 링크 공유 (MVP-T08)', () => {
  it('결과 하단과 화면 고정 두 곳에 [공유하기]가 있다', () => {
    mountSection()
    expect(wrapper.findAll('[data-testid="result-share"]')).toHaveLength(2)
  })

  it('Web Share API를 지원하면 공유창을 열고 링크의 ref는 share다', async () => {
    const share = vi.fn<(data: ShareData) => Promise<void>>().mockResolvedValue()
    const writeText = stubClipboard()
    vi.stubGlobal('navigator', { ...navigator, share, clipboard: { writeText } })
    mountSection()

    await wrapper.get('[data-testid="result-share"]').trigger('click')
    await flushPromises()

    expect(share).toHaveBeenCalledOnce()
    expect(share.mock.calls[0]![0].url).toBe(
      `${ORIGIN}/share/S-T-I?period=1to3y&topic=semiconductor&ref=share`,
    )
    expect(writeText).not.toHaveBeenCalled()
  })

  it('지원하지 않으면 링크를 복사하고 ref는 copy이며 복사됐다고 알린다', async () => {
    const writeText = stubClipboard()
    mountSection()

    await wrapper.get('[data-testid="result-share"]').trigger('click')
    await flushPromises()

    expect(writeText).toHaveBeenCalledWith(
      `${ORIGIN}/share/S-T-I?period=1to3y&topic=semiconductor&ref=copy`,
    )
    expect(toastMessages()).toEqual(['공유창을 열 수 없어서 링크를 대신 복사했어요'])
  })

  it('공유창을 닫으면(AbortError) 복사로 넘어가거나 알리지 않는다', async () => {
    const share = vi
      .fn<(data: ShareData) => Promise<void>>()
      .mockRejectedValue(new DOMException('취소', 'AbortError'))
    const writeText = vi.fn<(text: string) => Promise<void>>().mockResolvedValue()
    vi.stubGlobal('navigator', { ...navigator, share, clipboard: { writeText } })
    mountSection()

    await wrapper.get('[data-testid="result-share"]').trigger('click')
    await flushPromises()

    expect(writeText).not.toHaveBeenCalled()
    expect(toastMessages()).toEqual([])
  })

  it('공유창이 다른 이유로 실패하면(NotAllowedError) ref=copy 링크를 복사하고 알린다', async () => {
    const share = vi
      .fn<(data: ShareData) => Promise<void>>()
      .mockRejectedValue(new DOMException('막힘', 'NotAllowedError'))
    const writeText = vi.fn<(text: string) => Promise<void>>().mockResolvedValue()
    vi.stubGlobal('navigator', { ...navigator, share, clipboard: { writeText } })
    vi.spyOn(console, 'error').mockImplementation(() => {})
    mountSection()

    await wrapper.get('[data-testid="result-share"]').trigger('click')
    await flushPromises()

    expect(writeText).toHaveBeenCalledWith(
      `${ORIGIN}/share/S-T-I?period=1to3y&topic=semiconductor&ref=copy`,
    )
    expect(toastMessages()).toEqual(['공유창을 열 수 없어서 링크를 대신 복사했어요'])
  })

  it('[링크 복사]는 ref=copy 링크를 복사하고 복사됐다고 알린다', async () => {
    const writeText = stubClipboard()
    mountSection()

    await wrapper.get('[data-testid="result-copy-link"]').trigger('click')
    await flushPromises()

    expect(writeText).toHaveBeenCalledWith(
      `${ORIGIN}/share/S-T-I?period=1to3y&topic=semiconductor&ref=copy`,
    )
    expect(toastMessages()).toEqual(['링크를 복사했어요'])
  })

  it('클립보드가 막혀 있으면 주소를 직접 복사하라고 알린다', async () => {
    stubClipboard(vi.fn<(text: string) => Promise<void>>().mockRejectedValue(new Error('막힘')))
    mountSection()

    await wrapper.get('[data-testid="result-copy-link"]').trigger('click')
    await flushPromises()

    expect(toastMessages()).toEqual(['복사가 막혀 있어요. 아래 주소를 직접 복사해주세요'])
  })

  it('미리보기는 받는 사람의 공유 화면을 미리보기 상태로 연다', async () => {
    mountSection()

    await wrapper.get('[data-testid="result-share-preview"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe(
      '/test/shared/S-T-I?period=1to3y&topic=semiconductor',
    )
    expect(router.options.history.state).toMatchObject({ sharePreview: true })
  })

  it('미리보기는 주소 링크가 아니라 새 탭으로 상태 없이 열 수 없다', () => {
    mountSection()
    const preview = wrapper.get('[data-testid="result-share-preview"]')
    expect(preview.element.tagName).toBe('BUTTON')
    expect(preview.attributes('href')).toBeUndefined()
  })

  it('보여 주는 링크에는 결과 ID가 없다', () => {
    mountSection()
    const url = wrapper.get('[data-testid="result-share-url"]').text()
    expect(url).toBe(`${ORIGIN}/share/S-T-I?period=1to3y&topic=semiconductor&ref=copy`)
    expect(url).not.toContain(RESULT.resultId)
  })
})

describe('결과 이미지 공유 (MVP-T07)', () => {
  it('결과 하단과 화면 고정 두 곳에 [이미지 공유]가 있다', () => {
    mountSection()
    expect(wrapper.findAll('[data-testid="result-share-image"]')).toHaveLength(2)
  })
})

describe('공유 클릭 기록 (MVP-T11)', () => {
  function stubShare(share: (data: ShareData) => Promise<void>) {
    const writeText = vi.fn<(text: string) => Promise<void>>().mockResolvedValue()
    vi.stubGlobal('navigator', { ...navigator, share, clipboard: { writeText } })
  }

  async function click(testId: string) {
    await wrapper.get(`[data-testid="${testId}"]`).trigger('click')
    await flushPromises()
  }

  it('공유창을 열면 공유 방식 share로 공유 클릭을 남긴다', async () => {
    stubShare(vi.fn<(data: ShareData) => Promise<void>>().mockResolvedValue())
    mountSection()

    await click('result-share')

    expect(recorded()).toEqual([{ eventType: 'share_click', shareChannel: 'share' }])
  })

  it('공유창을 쓸 수 없어 링크를 대신 복사하면 copy로 남긴다', async () => {
    stubClipboard()
    mountSection()

    await click('result-share')

    expect(recorded()).toEqual([{ eventType: 'share_click', shareChannel: 'copy' }])
  })

  it('[링크 복사]를 누르면 copy로 남긴다', async () => {
    stubClipboard()
    mountSection()

    await click('result-copy-link')

    expect(recorded()).toEqual([{ eventType: 'share_click', shareChannel: 'copy' }])
  })

  it('공유창을 열었다가 닫아도(AbortError) share 한 건이다', async () => {
    stubShare(
      vi
        .fn<(data: ShareData) => Promise<void>>()
        .mockRejectedValue(new DOMException('취소', 'AbortError')),
    )
    mountSection()

    await click('result-share')

    expect(recorded()).toEqual([{ eventType: 'share_click', shareChannel: 'share' }])
  })

  it('공유창이 실패해 복사로 넘어가면 copy 한 건만 남긴다', async () => {
    stubShare(
      vi
        .fn<(data: ShareData) => Promise<void>>()
        .mockRejectedValue(new DOMException('막힘', 'NotAllowedError')),
    )
    vi.spyOn(console, 'error').mockImplementation(() => {})
    mountSection()

    await click('result-share')

    expect(recorded()).toEqual([{ eventType: 'share_click', shareChannel: 'copy' }])
  })

  it('대체 복사에서 클립보드 쓰기가 실패해도 copy 한 건으로 남긴다', async () => {
    stubClipboard(vi.fn<(text: string) => Promise<void>>().mockRejectedValue(new Error('막힘')))
    vi.spyOn(console, 'error').mockImplementation(() => {})
    mountSection()

    await click('result-share')

    expect(recorded()).toEqual([{ eventType: 'share_click', shareChannel: 'copy' }])
  })

  it('기록이 끝나지 않아도 공유창을 연다', async () => {
    vi.mocked(recordRiskProfileEvent).mockReturnValueOnce(new Promise(() => {}))
    const share = vi.fn<(data: ShareData) => Promise<void>>().mockResolvedValue()
    stubShare(share)
    mountSection()

    await click('result-share')

    expect(share).toHaveBeenCalledOnce()
  })
})
