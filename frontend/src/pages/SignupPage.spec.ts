import { beforeEach, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import SignupPage from './SignupPage.vue'

const { replace, query } = vi.hoisted(() => ({
  replace: vi.fn<(to: string) => void>(),
  query: {} as { returnTo?: string },
}))
vi.mock('vue-router', () => ({ useRouter: () => ({ replace }), useRoute: () => ({ query }) }))
const { askTransfer } = vi.hoisted(() => ({ askTransfer: vi.fn<() => Promise<void>>() }))
vi.mock('@/features/risk-profile', () => ({ askGuestResultTransfer: askTransfer }))

/** 저장 선택이 끝나지 않은 채로 둔다. 돌려받은 함수를 부르면 끝난다 */
function holdTransfer() {
  let finish!: () => void
  askTransfer.mockReturnValueOnce(new Promise<void>((resolve) => (finish = resolve)))
  return () => finish()
}

let wrapper: ReturnType<typeof mount> | undefined

beforeEach(() => {
  askTransfer.mockReset().mockResolvedValue()
  replace.mockClear()
  delete query.returnTo
})

async function signUp() {
  wrapper = mount(SignupPage, {
    global: {
      stubs: {
        AppLayout: { template: '<slot />' },
        SignupForm: {
          template: '<button @click="$emit(\'signed-up\')">가입</button>',
          emits: ['signed-up'],
        },
      },
    },
  })
  await wrapper.get('button').trigger('click')
  await flushPromises()
}

it('돌아갈 곳이 없으면 랜딩을 거치지 않고 ETF 목록(/etfs)으로 간다 (MVP-A03)', async () => {
  await signUp()
  expect(replace).toHaveBeenLastCalledWith('/etfs')
})

it('로그인 화면에서 넘어온 돌아갈 곳으로 가입 뒤 돌아간다 (MVP-A03)', async () => {
  query.returnTo = '/etfs/069500?tab=info'
  await signUp()
  expect(replace).toHaveBeenLastCalledWith('/etfs/069500?tab=info')
})

it.each(['https://evil.example', '//evil.example', '/signup'])(
  '허용하지 않는 돌아갈 곳이면 /etfs로 간다: %s',
  async (returnTo) => {
    query.returnTo = returnTo
    await signUp()
    expect(replace).toHaveBeenLastCalledWith('/etfs')
  },
)

it('가입한 뒤 비회원 테스트 결과 저장 선택을 마치고 나서 돌아간다 (MVP-T12 보충)', async () => {
  const finish = holdTransfer()
  await signUp()
  expect(askTransfer).toHaveBeenCalledOnce()
  expect(replace).not.toHaveBeenCalled()

  finish()
  await flushPromises()
  expect(replace).toHaveBeenLastCalledWith('/etfs')
})

it('저장 선택을 기다리는 동안 다른 화면으로 옮겨 갔으면 돌아가지 않는다', async () => {
  const finish = holdTransfer()
  await signUp()
  wrapper!.unmount()

  finish()
  await flushPromises()
  expect(replace).not.toHaveBeenCalled()
})
