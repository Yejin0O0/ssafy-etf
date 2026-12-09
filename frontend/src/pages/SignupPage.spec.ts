import { beforeEach, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import SignupPage from './SignupPage.vue'

const { replace, query } = vi.hoisted(() => ({
  replace: vi.fn<(to: string) => void>(),
  query: {} as { returnTo?: string },
}))
vi.mock('vue-router', () => ({ useRouter: () => ({ replace }), useRoute: () => ({ query }) }))

beforeEach(() => {
  replace.mockClear()
  delete query.returnTo
})

async function signUp() {
  const wrapper = mount(SignupPage, {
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
