import { expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import LoginPage from './LoginPage.vue'

const { replace, query } = vi.hoisted(() => ({
  replace: vi.fn<(to: string) => void>(),
  query: {} as { returnTo?: string },
}))
vi.mock('vue-router', () => ({ useRouter: () => ({ replace }), useRoute: () => ({ query }) }))

it.each([
  [undefined, '/etfs'],
  ['/me', '/me'],
  ['/community?tab=following&page=2', '/community?tab=following&page=2'],
  ['/community', '/community'],
  ['/communityx', '/etfs'],
  ['//example.com/community', '/etfs'],
  ['https://example.com', '/etfs'],
])('로그인 성공 뒤 허용된 복귀 주소만 사용한다: %s', async (returnTo, destination) => {
  query.returnTo = returnTo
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
  expect(replace).toHaveBeenLastCalledWith(destination)
  wrapper.unmount()
})
