import { expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import SignupPage from './SignupPage.vue'

const { replace } = vi.hoisted(() => ({ replace: vi.fn<(to: string) => void>() }))
vi.mock('vue-router', () => ({ useRouter: () => ({ replace }) }))

it('가입을 마치면 랜딩을 거치지 않고 ETF 목록(/etfs)으로 간다 (MVP-A03)', async () => {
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
  expect(replace).toHaveBeenLastCalledWith('/etfs')
})
