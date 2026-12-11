import { beforeEach, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import PasswordResetPage from './PasswordResetPage.vue'

const { replace, query } = vi.hoisted(() => ({
  replace: vi.fn<(to: unknown) => void>(),
  query: {} as { token?: string },
}))
vi.mock('vue-router', () => ({
  useRouter: () => ({ replace }),
  useRoute: () => ({ query }),
}))

function mountPage() {
  return mount(PasswordResetPage, {
    global: {
      stubs: {
        AppLayout: { template: '<slot />' },
        PasswordResetForm: {
          props: ['token'],
          template: '<button data-token="token" @click="$emit(\'reset\')">{{ token }}</button>',
          emits: ['reset'],
        },
      },
    },
  })
}

beforeEach(() => {
  replace.mockClear()
  delete query.token
})

it('링크의 token을 재설정 폼에 넘긴다', () => {
  query.token = 'reset-token'
  expect(mountPage().find('button').text()).toBe('reset-token')
})

it('재설정하면 자동 로그인 없이 로그인 화면으로 가서 안내를 띄운다 (MVP-A04)', async () => {
  query.token = 'reset-token'
  await mountPage().find('button').trigger('click')
  expect(replace).toHaveBeenCalledWith({ path: '/login', query: { notice: 'password-reset' } })
})
