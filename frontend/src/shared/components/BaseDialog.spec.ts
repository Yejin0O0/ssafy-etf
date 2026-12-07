import { afterEach, describe, expect, it } from 'vitest'
import { mount, type VueWrapper } from '@vue/test-utils'
import { nextTick } from 'vue'

import BaseDialog from './BaseDialog.vue'

let w: VueWrapper | undefined
afterEach(() => {
  w?.unmount()
  document.body.innerHTML = ''
  document.body.style.overflow = ''
})

const setup = (isOpen = true) => {
  w = mount(BaseDialog, {
    props: {
      isOpen,
      title: '탈퇴할까요?',
      description: '관심 ETF와 투자 스타일 테스트 결과가 바로 지워져요.',
    },
    slots: { actions: '<button data-a>취소</button><button data-b>탈퇴하기</button>' },
    attachTo: document.body,
  })
  return w
}
const dialog = () => document.querySelector<HTMLElement>('[role="dialog"]')

describe('BaseDialog', () => {
  it('열리면 body에 aria-modal 창을 그리고 제목·설명을 연결한다', async () => {
    setup()
    await nextTick()
    const d = dialog()!
    expect(d.getAttribute('aria-modal')).toBe('true')
    expect(document.getElementById(d.getAttribute('aria-labelledby')!)!.textContent).toBe(
      '탈퇴할까요?',
    )
    expect(document.getElementById(d.getAttribute('aria-describedby')!)!.textContent).toContain(
      '바로 지워져요',
    )
  })

  it('닫혀 있으면 아무것도 그리지 않는다', () => {
    setup(false)
    expect(dialog()).toBeNull()
  })

  it('열리면 창 안의 첫 버튼으로 포커스를 옮긴다', async () => {
    setup()
    await nextTick()
    await nextTick()
    expect(document.activeElement?.hasAttribute('data-a')).toBe(true)
  })

  it('Esc를 누르면 update:isOpen(false)를 보낸다', async () => {
    setup()
    await nextTick()
    dialog()!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
    expect(w!.emitted('update:isOpen')?.[0]).toEqual([false])
  })

  it('바깥(어두운 배경)을 누르면 닫고, 창 안을 누르면 닫지 않는다', async () => {
    setup()
    await nextTick()
    dialog()!.dispatchEvent(new MouseEvent('click', { bubbles: true }))
    expect(w!.emitted('update:isOpen')).toBeUndefined()
    document
      .querySelector<HTMLElement>('[data-scrim]')!
      .dispatchEvent(new MouseEvent('click', { bubbles: true }))
    expect(w!.emitted('update:isOpen')?.[0]).toEqual([false])
  })

  it('Tab이 창 밖으로 나가지 않는다 (마지막에서 Tab → 처음)', async () => {
    setup()
    await nextTick()
    await nextTick()
    const last = document.querySelector<HTMLElement>('[data-b]')!
    last.focus()
    dialog()!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Tab', bubbles: true }))
    expect(document.activeElement?.hasAttribute('data-a')).toBe(true)
  })

  it('닫히면 연 버튼으로 포커스를 돌려준다', async () => {
    const opener = document.createElement('button')
    document.body.append(opener)
    opener.focus()
    setup()
    await nextTick()
    await w!.setProps({ isOpen: false })
    await nextTick()
    expect(document.activeElement).toBe(opener)
  })

  it('창 안 글자를 눌러 포커스가 창 자체에 있을 때 Shift+Tab을 누르면 마지막 버튼으로 간다', async () => {
    setup()
    await nextTick()
    await nextTick()
    dialog()!.focus()
    const e = new KeyboardEvent('keydown', {
      key: 'Tab',
      shiftKey: true,
      bubbles: true,
      cancelable: true,
    })
    dialog()!.dispatchEvent(e)
    expect(e.defaultPrevented).toBe(true)
    expect(document.activeElement?.hasAttribute('data-b')).toBe(true)
  })

  it('닫힌 창이 새로 붙어도 다른 창이 건 스크롤 잠금을 풀지 않는다', async () => {
    document.body.style.overflow = 'hidden'
    setup(false)
    await nextTick()
    expect(document.body.style.overflow).toBe('hidden')
  })

  it('창 두 개가 열렸다 하나만 닫히면 스크롤 잠금을 유지하고, 둘 다 닫히면 푼다', async () => {
    setup()
    const second = mount(BaseDialog, {
      props: { isOpen: true, title: '두 번째' },
      attachTo: document.body,
    })
    await nextTick()
    await second.setProps({ isOpen: false })
    expect(document.body.style.overflow).toBe('hidden')
    await w!.setProps({ isOpen: false })
    expect(document.body.style.overflow).toBe('')
    second.unmount()
  })
})
