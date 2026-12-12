import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import { useToast } from '@/shared/composables/useToast'
import { recordRiskProfileEvent } from '../api/riskProfileEvents'
import type { RiskProfileEventRequest, RiskProfileResult } from '../types'
import { renderShareImage } from '../shareImage'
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
vi.mock('../shareImage', async (importOriginal) => ({
  ...(await importOriginal<typeof import('../shareImage')>()),
  renderShareImage: vi.fn<(profileType: string, serviceHost: string) => Promise<Blob>>(() =>
    Promise.resolve(new Blob(['png'], { type: 'image/png' })),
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
  const DOWNLOAD_REQUESTED =
    '다운로드를 요청했어요. 파일이 보이면 인스타 스토리에 올려 보세요. 없으면 이미지 공유를 다시 눌러 주세요.'

  // 저장은 다운로드 링크 클릭이다. 누른 링크의 파일 이름을 모은다
  function spyDownload() {
    vi.stubGlobal('URL', { ...URL, createObjectURL: () => 'blob:test', revokeObjectURL: () => {} })
    const names: string[] = []
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (
      this: HTMLAnchorElement,
    ) {
      names.push(this.download)
    })
    return names
  }

  function stubFileShare(
    share: (data: ShareData) => Promise<void>,
    canShare: ((data: ShareData) => boolean) | undefined = () => true,
  ) {
    vi.stubGlobal('navigator', { ...navigator, share, canShare })
  }

  async function clickImageShare(warm = true) {
    const button = wrapper.get('[data-testid="result-share-image"]')
    if (warm) {
      await button.trigger('pointerdown')
      await flushPromises()
    }
    await button.trigger('click')
    await flushPromises()
  }

  it('결과 하단과 화면 고정 두 곳에 [이미지 공유]가 있다', () => {
    mountSection()
    expect(wrapper.findAll('[data-testid="result-share-image"]')).toHaveLength(2)
  })

  it('파일 공유를 지원하면 그 유형의 PNG 파일 하나로 공유창을 열고 저장하지 않는다', async () => {
    const share = vi.fn<(data: ShareData) => Promise<void>>().mockResolvedValue()
    stubFileShare(share)
    const downloads = spyDownload()
    mountSection()

    await clickImageShare()

    expect(vi.mocked(renderShareImage)).toHaveBeenCalledWith('S-T-I', window.location.host)
    expect(share).toHaveBeenCalledOnce()
    const files = share.mock.calls[0]![0].files!
    expect(files).toHaveLength(1)
    expect(files[0]!.name).toBe('S-T-I.png')
    expect(files[0]!.type).toBe('image/png')
    expect(downloads).toEqual([])
  })

  it('첫 클릭에 PNG가 늦으면 저장하지 않고 다음 클릭의 즉시 공유를 안내한다', async () => {
    let finishImage!: (blob: Blob) => void
    vi.mocked(renderShareImage).mockImplementationOnce(
      () => new Promise<Blob>((resolve) => (finishImage = resolve)),
    )
    const share = vi.fn<(data: ShareData) => Promise<void>>().mockResolvedValue()
    stubFileShare(share)
    const downloads = spyDownload()
    mountSection()

    await clickImageShare(false)
    finishImage(new Blob(['png'], { type: 'image/png' }))
    await flushPromises()

    expect(share).not.toHaveBeenCalled()
    expect(downloads).toEqual([])
    expect(toastMessages()).toContain('이미지가 준비됐어요. 이미지 공유를 한 번 더 눌러 주세요.')

    const button = wrapper.get('[data-testid="result-share-image"]').element as HTMLButtonElement
    button.click()
    expect(share).toHaveBeenCalledOnce()
    expect(downloads).toEqual([])
    await flushPromises()
  })

  it('이전 PNG가 생성 중이어도 새 결과의 공유를 시작할 수 있다', async () => {
    let finishOldImage!: (blob: Blob) => void
    vi.mocked(renderShareImage).mockImplementationOnce(
      () => new Promise<Blob>((resolve) => (finishOldImage = resolve)),
    )
    const share = vi.fn<(data: ShareData) => Promise<void>>().mockResolvedValue()
    stubFileShare(share)
    const downloads = spyDownload()
    mountSection()

    await clickImageShare(false)
    await wrapper.setProps({ result: { ...RESULT, profileType: 'D-M-I' } })
    await clickImageShare()

    expect(share).toHaveBeenCalledOnce()
    expect(share.mock.calls[0]?.[0].files?.[0]?.name).toBe('D-M-I.png')
    finishOldImage(new Blob(['png'], { type: 'image/png' }))
    await flushPromises()
    expect(share).toHaveBeenCalledOnce()
    expect(downloads).toEqual([])
  })

  it('공유창을 닫으면(AbortError) 저장하거나 알리지 않는다', async () => {
    stubFileShare(
      vi
        .fn<(data: ShareData) => Promise<void>>()
        .mockRejectedValue(new DOMException('취소', 'AbortError')),
    )
    const downloads = spyDownload()
    mountSection()

    await clickImageShare()

    expect(downloads).toEqual([])
    expect(toastMessages()).toEqual([])
  })

  it('파일 공유를 지원하지 않으면 이미지를 저장하고 인스타 스토리 안내를 띄운다', async () => {
    const share = vi.fn<(data: ShareData) => Promise<void>>().mockResolvedValue()
    stubFileShare(share, () => false)
    const downloads = spyDownload()
    mountSection()

    await clickImageShare()

    expect(share).not.toHaveBeenCalled()
    expect(downloads).toEqual(['S-T-I.png'])
    expect(toastMessages()).toEqual([DOWNLOAD_REQUESTED])
  })

  it('canShare가 없는 브라우저도 저장하고 안내한다', async () => {
    vi.stubGlobal('navigator', { ...navigator, share: undefined, canShare: undefined })
    const downloads = spyDownload()
    mountSection()

    await clickImageShare()

    expect(downloads).toEqual(['S-T-I.png'])
    expect(toastMessages()).toEqual([DOWNLOAD_REQUESTED])
  })

  it('공유창이 다른 이유로 실패하면(NotAllowedError) 저장으로 넘어간다', async () => {
    stubFileShare(
      vi
        .fn<(data: ShareData) => Promise<void>>()
        .mockRejectedValue(new DOMException('막힘', 'NotAllowedError')),
    )
    vi.spyOn(console, 'error').mockImplementation(() => {})
    const downloads = spyDownload()
    mountSection()

    await clickImageShare()

    expect(downloads).toEqual(['S-T-I.png'])
    expect(toastMessages()).toEqual([DOWNLOAD_REQUESTED])
  })

  it.each(['결과가 바뀌면', '화면을 떠나면'])(
    'PNG 생성 중 %s 이전 결과를 공유하거나 저장하지 않는다',
    async (event) => {
      let finishImage!: (blob: Blob) => void
      vi.mocked(renderShareImage).mockImplementationOnce(
        () => new Promise<Blob>((resolve) => (finishImage = resolve)),
      )
      const share = vi.fn<(data: ShareData) => Promise<void>>().mockResolvedValue()
      const canShare = vi.fn<(data: ShareData) => boolean>(() => false)
      stubFileShare(share, canShare)
      const downloads = spyDownload()
      mountSection()

      await clickImageShare(false)
      if (event === '화면을 떠나면') wrapper.unmount()
      else await wrapper.setProps({ result: { ...RESULT, profileType: 'D-M-I' } })
      finishImage(new Blob(['png'], { type: 'image/png' }))
      await flushPromises()

      expect(canShare).not.toHaveBeenCalled()
      expect(share).not.toHaveBeenCalled()
      expect(downloads).toEqual([])
      expect(toastMessages()).toEqual([])
    },
  )

  it('이전 결과의 공유창이 실패해도 결과 교체 뒤에는 저장하지 않는다', async () => {
    let failShare!: (error: Error) => void
    const share = vi.fn<(data: ShareData) => Promise<void>>(
      () => new Promise<void>((_, reject) => (failShare = reject)),
    )
    stubFileShare(share)
    const downloads = spyDownload()
    mountSection()

    await clickImageShare()
    await wrapper.setProps({ result: { ...RESULT, profileType: 'D-M-I' } })
    failShare(new DOMException('막힘', 'NotAllowedError'))
    await flushPromises()

    expect(downloads).toEqual([])
    expect(toastMessages()).toEqual([])
  })

  it('이미지를 만들지 못하면 다시 해 보라고 알린다', async () => {
    vi.mocked(renderShareImage).mockRejectedValueOnce(new Error('캔버스 없음'))
    vi.spyOn(console, 'error').mockImplementation(() => {})
    const downloads = spyDownload()
    mountSection()

    await clickImageShare(false)

    expect(downloads).toEqual([])
    expect(toastMessages()).toEqual(['이미지를 만들지 못했어요. 다시 해 주세요'])

    await clickImageShare()

    expect(downloads).toEqual(['S-T-I.png'])
  })

  it('화면을 열기만 해서는 이미지를 그리지 않는다', async () => {
    vi.mocked(renderShareImage).mockClear()
    mountSection()
    await flushPromises()

    expect(vi.mocked(renderShareImage)).not.toHaveBeenCalled()
  })

  it('누르기 시작하면(pointerdown) 미리 그려 두고, 같은 유형은 한 번만 그린다', async () => {
    const share = vi.fn<(data: ShareData) => Promise<void>>().mockResolvedValue()
    stubFileShare(share)
    vi.mocked(renderShareImage).mockClear()
    mountSection()

    await wrapper.get('[data-testid="result-share-image"]').trigger('pointerdown')
    expect(vi.mocked(renderShareImage)).toHaveBeenCalledOnce()

    await clickImageShare()
    await clickImageShare()

    expect(vi.mocked(renderShareImage)).toHaveBeenCalledOnce()
    expect(share).toHaveBeenCalledTimes(2)
  })

  it('공유창이 열려 있는 동안 다시 눌러도 공유창을 또 열거나 저장하지 않는다', async () => {
    let close!: () => void
    const share = vi
      .fn<(data: ShareData) => Promise<void>>()
      .mockImplementationOnce(() => new Promise<void>((resolve) => (close = resolve)))
    stubFileShare(share)
    const downloads = spyDownload()
    mountSection()

    await clickImageShare()
    await clickImageShare()
    close()
    await flushPromises()

    expect(share).toHaveBeenCalledOnce()
    expect(downloads).toEqual([])
  })

  it('공유창으로 보내도 이벤트를 남기지 않는다 (MVP-T11)', async () => {
    stubFileShare(vi.fn<(data: ShareData) => Promise<void>>().mockResolvedValue())
    spyDownload()
    mountSection()

    await clickImageShare()

    expect(recorded()).toEqual([])
  })

  it('저장으로 넘어가도 이벤트를 남기지 않는다 (MVP-T11)', async () => {
    stubFileShare(vi.fn<(data: ShareData) => Promise<void>>(), () => false)
    spyDownload()
    mountSection()

    await clickImageShare()

    expect(recorded()).toEqual([])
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
