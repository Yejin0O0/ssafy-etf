import { describe, expect, it } from 'vitest'
import { mount, RouterLinkStub } from '@vue/test-utils'

import router from '@/router'

import NotFoundPage from './NotFoundPage.vue'

describe('NotFoundPage', () => {
  it('없는 주소는 not-found 라우트로 간다', () => {
    expect(router.resolve('/etfs/999999/없는-화면').name).toBe('not-found')
  })

  it('안내 문구와 메인으로 가는 버튼을 보여준다', () => {
    const w = mount(NotFoundPage, {
      global: { stubs: { RouterLink: RouterLinkStub, AppLayout: { template: '<slot />' } } },
    })
    expect(w.text()).toContain('페이지를 찾을 수 없어요')
    expect(w.findComponent(RouterLinkStub).props('to')).toBe('/')
  })
})
