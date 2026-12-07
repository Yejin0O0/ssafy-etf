import { afterEach, describe, expect, it } from 'vitest'
import { mount, type VueWrapper } from '@vue/test-utils'
import { nextTick } from 'vue'

import LoginPromptDialog from './LoginPromptDialog.vue'

let w: VueWrapper | undefined
afterEach(() => {
  w?.unmount()
  document.body.innerHTML = ''
})

// MVP-A03 로그인 유도: 회원 기능을 누른 비회원에게 로그인을 안내한다
describe('LoginPromptDialog', () => {
  const setup = () => {
    w = mount(LoginPromptDialog, {
      props: { isOpen: true, reason: '로그인하면 관심 ETF에 담을 수 있어요.' },
      attachTo: document.body,
    })
    return w
  }

  it('"로그인이 필요해요" 제목과 이유를 보여준다', async () => {
    setup()
    await nextTick()
    expect(document.body.textContent).toContain('로그인이 필요해요')
    expect(document.body.textContent).toContain('로그인하면 관심 ETF에 담을 수 있어요.')
  })

  it('로그인을 누르면 login을 보낸다 (원래 화면으로 돌아오기는 auth가 맡는다)', async () => {
    setup()
    await nextTick()
    const btn = [...document.querySelectorAll('button')].find(
      (b) => b.textContent?.trim() === '로그인',
    )!
    btn.click()
    expect(w!.emitted('login')).toHaveLength(1)
  })

  it('취소를 누르면 닫기만 한다 (원래 화면 유지)', async () => {
    setup()
    await nextTick()
    const btn = [...document.querySelectorAll('button')].find(
      (b) => b.textContent?.trim() === '취소',
    )!
    btn.click()
    expect(w!.emitted('update:isOpen')?.[0]).toEqual([false])
    expect(w!.emitted('login')).toBeUndefined()
  })
})
