import { afterEach, describe, expect, it } from 'vitest'
import { mount, RouterLinkStub, type VueWrapper } from '@vue/test-utils'
import { nextTick } from 'vue'

import AppAccountMenu from './AppAccountMenu.vue'

const items = [{ label: '내 정보', to: '/me' }]
let w: VueWrapper | undefined

const setup = () => {
  w = mount(AppAccountMenu, {
    props: { nickname: '느긋한탐험가', items },
    global: { stubs: { RouterLink: RouterLinkStub } },
    attachTo: document.body,
  })
  return w
}

afterEach(() => w?.unmount())

describe('AppAccountMenu (로그인한 헤더의 닉네임 메뉴)', () => {
  it('닉네임 버튼이 메뉴를 연다는 것을 알린다', () => {
    const btn = setup().get('button')
    expect(btn.text()).toContain('느긋한탐험가')
    expect(btn.attributes('aria-haspopup')).toBe('menu')
    expect(btn.attributes('aria-expanded')).toBe('false')
  })

  it('누르면 메뉴를 열고 넘겨받은 항목과 로그아웃을 보여준다', async () => {
    const m = setup()
    await m.get('button').trigger('click')
    expect(m.get('button').attributes('aria-expanded')).toBe('true')
    const labels = m.findAll('[role="menuitem"]').map((i) => i.text())
    expect(labels).toEqual(['내 정보', '로그아웃'])
  })

  it('항목 링크는 넘겨받은 주소로 간다', async () => {
    const m = setup()
    await m.get('button').trigger('click')
    expect(m.findComponent(RouterLinkStub).props('to')).toBe('/me')
  })

  it('로그아웃을 누르면 logout을 보내고 메뉴를 닫는다', async () => {
    const m = setup()
    await m.get('button').trigger('click')
    const items = m.findAll('[role="menuitem"]')
    await items[items.length - 1]!.trigger('click')
    expect(m.emitted('logout')).toHaveLength(1)
    expect(m.find('[role="menu"]').exists()).toBe(false)
  })

  it('↓로 열면 첫 항목에 포커스가 가고, ↓↑로 항목을 옮긴다', async () => {
    const m = setup()
    await m.get('button').trigger('keydown', { key: 'ArrowDown' })
    await nextTick()
    const items = m.findAll('[role="menuitem"]')
    expect(document.activeElement).toBe(items[0]!.element)
    await items[0]!.trigger('keydown', { key: 'ArrowDown' })
    expect(document.activeElement).toBe(items[1]!.element)
    await items[1]!.trigger('keydown', { key: 'ArrowDown' })
    expect(document.activeElement).toBe(items[0]!.element)
  })

  it('Esc를 누르면 닫고 닉네임 버튼으로 포커스를 돌려준다', async () => {
    const m = setup()
    await m.get('button').trigger('keydown', { key: 'ArrowDown' })
    await nextTick()
    await m.findAll('[role="menuitem"]')[0]!.trigger('keydown', { key: 'Escape' })
    expect(m.find('[role="menu"]').exists()).toBe(false)
    expect(document.activeElement).toBe(m.get('button').element)
  })

  it('메뉴 밖을 누르면 닫는다', async () => {
    const m = setup()
    await m.get('button').trigger('click')
    document.body.dispatchEvent(new MouseEvent('pointerdown', { bubbles: true }))
    await nextTick()
    expect(m.find('[role="menu"]').exists()).toBe(false)
  })
})
