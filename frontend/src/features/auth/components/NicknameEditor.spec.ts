import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { ApiError, createAuthCanceledError, http } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import { useAuthStore } from '../stores/useAuthStore'
import { NICKNAME_CHECK_DELAY_MS } from '../api/useNicknameAvailability'
import NicknameEditor from './NicknameEditor.vue'

let wrapper: VueWrapper
let queries: QueryClient

beforeEach(() => {
  vi.useFakeTimers()
  setActivePinia(createPinia())
  queries = new QueryClient({ defaultOptions: { queries: { retry: false } } })
})
afterEach(() => {
  wrapper?.unmount()
  useToast().clear()
  queries.clear()
  vi.restoreAllMocks()
  vi.useRealTimers()
})

function render(nickname = 'Etf') {
  wrapper = mount(NicknameEditor, {
    props: { nickname },
    attachTo: document.body,
    global: { plugins: [[VueQueryPlugin, { queryClient: queries }]] },
  })
}
const button = (text: string) => wrapper.findAll('button').find((b) => b.text() === text)!
async function startEditing() {
  await button('닉네임 수정').trigger('click')
}
async function type(value: string) {
  await wrapper.find('input').setValue(value)
  vi.advanceTimersByTime(NICKNAME_CHECK_DELAY_MS)
  await flushPromises()
}
function mockAvailability(available: boolean, reason?: string) {
  return vi.spyOn(http, 'get').mockResolvedValue({ data: { available, reason } })
}

describe('NicknameEditor', () => {
  it('수정을 누르면 지금 닉네임이 채워진 입력창이 열린다', async () => {
    render()
    await startEditing()

    expect((wrapper.find('input').element as HTMLInputElement).value).toBe('Etf')
  })

  it('지금 닉네임과 완전히 같으면 저장 버튼을 누를 수 없다', async () => {
    render()
    await startEditing()

    expect(button('저장').attributes('disabled')).toBeDefined()
  })

  it('쓸 수 있는 새 닉네임을 저장하면 내 정보를 새 닉네임으로 바꾸고 보기 상태로 돌아가 토스트를 보여준다', async () => {
    mockAvailability(true)
    const patch = vi.spyOn(http, 'patch').mockResolvedValue({
      data: {
        memberId: 1,
        nickname: '새닉네임',
        loginType: 'EMAIL',
        email: null,
        followerCount: 0,
        followingCount: 0,
      },
    })
    render()
    await startEditing()
    await type('새닉네임')
    await button('저장').trigger('click')
    await flushPromises()

    expect(patch).toHaveBeenCalledWith(
      '/api/v1/members/me',
      { nickname: '새닉네임' },
      expect.anything(),
    )
    expect(wrapper.find('input').exists()).toBe(false)
    expect(queries.getQueryData(['my-info', useAuthStore().generation])).toMatchObject({
      nickname: '새닉네임',
    })
    expect(useToast().toasts.value.map((t) => t.message)).toContain('닉네임을 바꿨어요')
  })

  it('내 닉네임의 영문 대소문자만 바꾸면 중복 확인 없이 저장할 수 있다', async () => {
    const get = mockAvailability(false, 'DUPLICATED')
    render()
    await startEditing()
    await type('ETF')

    expect(get).not.toHaveBeenCalled()
    expect(button('저장').attributes('disabled')).toBeUndefined()
  })

  it('켈빈 기호(U+212A)처럼 소문자로 바꾸면 내 닉네임과 같아져도 허용 문자가 아니면 중복 확인을 거친다', async () => {
    const get = mockAvailability(false, 'INVALID_FORMAT')
    render('Ka')
    await startEditing()
    await type('\u212Aa')

    expect(get).toHaveBeenCalled()
    expect(button('저장').attributes('disabled')).toBeDefined()
  })

  it('저장하는 동안에는 입력을 바꿀 수 없다', async () => {
    mockAvailability(true)
    vi.spyOn(http, 'patch').mockReturnValue(new Promise(() => {}))
    render()
    await startEditing()
    await type('새닉네임')
    await button('저장').trigger('click')
    await flushPromises()

    expect(wrapper.find('input').attributes('disabled')).toBeDefined()
  })

  it('저장 전에 시작한 내 정보 조회가 늦게 끝나도 저장한 닉네임을 덮지 않는다', async () => {
    const key = ['my-info', useAuthStore().generation]
    queries.setQueryData(key, { nickname: 'Etf' })
    let finishStaleFetch: (value: unknown) => void = () => {}
    void queries.fetchQuery({
      queryKey: key,
      queryFn: () => new Promise((resolve) => (finishStaleFetch = resolve)),
    })
    mockAvailability(true)
    vi.spyOn(http, 'patch').mockResolvedValue({ data: { nickname: '새닉네임' } })
    render()
    await startEditing()
    await type('새닉네임')
    await button('저장').trigger('click')
    await flushPromises()
    finishStaleFetch({ nickname: 'Etf' })
    await flushPromises()

    expect(queries.getQueryData(key)).toMatchObject({ nickname: '새닉네임' })
  })

  it('저장 중 로그인 상태가 바뀌어 요청이 취소되면 토스트로 알린다', async () => {
    mockAvailability(true)
    vi.spyOn(http, 'patch').mockRejectedValue(createAuthCanceledError())
    render()
    await startEditing()
    await type('새닉네임')
    await button('저장').trigger('click')
    await flushPromises()

    expect(useToast().toasts.value.map((t) => t.message)).toContain(
      '로그인 상태가 바뀌었어요. 내 정보를 다시 확인해 주세요.',
    )
  })

  it('다른 회원이 쓰는 닉네임이면 안내를 보여주고 저장할 수 없다', async () => {
    mockAvailability(false, 'DUPLICATED')
    render()
    await startEditing()
    await type('투자자')

    expect(wrapper.text()).toContain('이미 쓰는 닉네임이에요')
    expect(button('저장').attributes('disabled')).toBeDefined()
  })

  it('규칙에 맞지 않으면 규칙 안내를 보여주고 저장할 수 없다', async () => {
    mockAvailability(false, 'TOO_SHORT')
    render()
    await startEditing()
    await type('a')

    expect(wrapper.text()).toContain('2~10자 한글·영문·숫자로 써 주세요')
    expect(button('저장').attributes('disabled')).toBeDefined()
  })

  it('취소를 누르면 입력을 버리고 원래 닉네임을 보여준다', async () => {
    mockAvailability(true)
    render()
    await startEditing()
    await type('새닉네임')
    await button('취소').trigger('click')

    expect(wrapper.find('input').exists()).toBe(false)
    expect(wrapper.text()).toContain('Etf')
    expect(wrapper.text()).not.toContain('새닉네임')
  })

  it('Esc를 누르면 입력을 버리고 원래 닉네임을 보여준다', async () => {
    mockAvailability(true)
    render()
    await startEditing()
    await type('새닉네임')
    await wrapper.find('input').trigger('keydown', { key: 'Escape' })

    expect(wrapper.find('input').exists()).toBe(false)
    expect(wrapper.text()).toContain('Etf')
  })

  it('저장 직전에 다른 회원이 차지하면 중복 안내를 보여주고 입력을 유지한다', async () => {
    mockAvailability(true)
    vi.spyOn(http, 'patch').mockRejectedValue(new ApiError(409, 'MEMBER_NICKNAME_DUPLICATED', []))
    render()
    await startEditing()
    await type('새닉네임')
    await button('저장').trigger('click')
    await flushPromises()

    expect((wrapper.find('input').element as HTMLInputElement).value).toBe('새닉네임')
    expect(wrapper.text()).toContain('이미 쓰는 닉네임이에요')
  })

  it('편집 중 다른 계정으로 바뀌면 이전 회원의 편집을 닫는다', async () => {
    useAuthStore().setAccessToken('access')
    render()
    await startEditing()
    useAuthStore().logout()
    await flushPromises()

    expect(wrapper.find('input').exists()).toBe(false)
  })

  it('편집을 시작한 회원의 인증 세대로 변경을 보낸다', async () => {
    mockAvailability(true)
    const patch = vi.spyOn(http, 'patch').mockResolvedValue({ data: { nickname: '새닉네임' } })
    render()
    await startEditing()
    await type('새닉네임')
    await button('저장').trigger('click')
    await flushPromises()

    expect(patch).toHaveBeenCalledWith(
      '/api/v1/members/me',
      { nickname: '새닉네임' },
      {
        memberAuthGeneration: useAuthStore().generation,
      },
    )
  })

  it('저장에 실패하면 입력을 유지하고 다시 저장할 수 있다', async () => {
    mockAvailability(true)
    vi.spyOn(http, 'patch').mockRejectedValue(new ApiError(500, 'INTERNAL_ERROR', []))
    render()
    await startEditing()
    await type('새닉네임')
    await button('저장').trigger('click')
    await flushPromises()

    expect((wrapper.find('input').element as HTMLInputElement).value).toBe('새닉네임')
    expect(wrapper.find('[role="alert"]').exists()).toBe(true)
    expect(button('저장').attributes('disabled')).toBeUndefined()
  })
})
