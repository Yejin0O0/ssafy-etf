import { expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import LoginPage from './LoginPage.vue'

const { replace } = vi.hoisted(() => ({ replace: vi.fn<(to: string) => void>() }))
vi.mock('vue-router', () => ({ useRouter: () => ({ replace }) }))

it('로그인 성공 뒤 /로 이동한다', async () => {
  const wrapper = mount(LoginPage, {
    global: {
      stubs: {
        AppLayout: { template: '<slot />' },
        LoginForm: {
          template: '<button @click="$emit(\'logged-in\')">로그인</button>',
          emits: ['logged-in'],
        },
      },
    },
  })
  await wrapper.get('button').trigger('click')
  expect(replace).toHaveBeenCalledWith('/')
  wrapper.unmount()
})
