import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { QueryClient, VueQueryPlugin } from '@tanstack/vue-query'
import { ApiError } from '@/shared/api'
import PasswordForgotForm from './PasswordForgotForm.vue'
import { requestPasswordReset } from '../api/authApi'

vi.mock('../api/authApi')
let wrapper: VueWrapper

afterEach(() => {
  wrapper?.unmount()
  vi.resetAllMocks()
})

function mountForm() {
  wrapper = mount(PasswordForgotForm, {
    global: { plugins: [[VueQueryPlugin, { queryClient: new QueryClient() }]] },
  })
  return wrapper
}

async function submit(email: string) {
  await wrapper.find('input[name="email"]').setValue(email)
  await wrapper.find('form').trigger('submit')
  await flushPromises()
}

describe('PasswordForgotForm (MVP-A04)', () => {
  it('가입 여부와 관계없이 202면 메일을 보냈어요와 스팸함 안내를 보여준다', async () => {
    vi.mocked(requestPasswordReset).mockResolvedValue(undefined)
    mountForm()
    await submit('nobody@example.com')
    expect(requestPasswordReset).toHaveBeenCalledWith('nobody@example.com')
    expect(wrapper.text()).toContain('메일을 보냈어요')
    expect(wrapper.text()).toContain('메일이 안 보이면 스팸함을 확인해 주세요')
    expect(wrapper.find('form').exists()).toBe(false)
  })

  it('요청이 실패하면 입력 화면에 안내를 남긴다', async () => {
    vi.mocked(requestPasswordReset).mockRejectedValue(new ApiError(500, 'INTERNAL_ERROR', []))
    mountForm()
    await submit('user@example.com')
    expect(wrapper.find('[role="alert"]').exists()).toBe(true)
    expect(wrapper.text()).not.toContain('메일을 보냈어요')
  })
})
