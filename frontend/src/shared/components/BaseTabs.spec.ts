import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import BaseTabs from './BaseTabs.vue'

const items = [
  { value: 'price', label: '가격' },
  { value: 'holdings', label: '구성 종목' },
  { value: 'fee', label: '보수' },
]

describe('BaseTabs', () => {
  it('tablist 안에 탭을 그리고 고른 탭에 aria-selected를 준다', () => {
    const w = mount(BaseTabs, { props: { items, modelValue: 'holdings', label: '상세 구역' } })
    expect(w.get('[role="tablist"]').attributes('aria-label')).toBe('상세 구역')
    const tabs = w.findAll('[role="tab"]')
    expect(tabs).toHaveLength(3)
    expect(tabs[1]!.attributes('aria-selected')).toBe('true')
    expect(tabs[1]!.classes()).toEqual(expect.arrayContaining(['bg-ink', 'text-white']))
    expect(tabs[0]!.attributes('aria-selected')).toBe('false')
  })

  it('고른 탭만 Tab 키로 들어온다 (tabindex 0, 나머지 -1)', () => {
    const w = mount(BaseTabs, { props: { items, modelValue: 'price', label: '구역' } })
    expect(w.findAll('[role="tab"]').map((t) => t.attributes('tabindex'))).toEqual([
      '0',
      '-1',
      '-1',
    ])
  })

  it('누르면 update:modelValue를 보낸다', async () => {
    const w = mount(BaseTabs, { props: { items, modelValue: 'price', label: '구역' } })
    await w.findAll('[role="tab"]')[2]!.trigger('click')
    expect(w.emitted('update:modelValue')?.[0]).toEqual(['fee'])
  })

  it('→ ← 키로 옆 탭으로 옮긴다 (끝에서는 처음으로)', async () => {
    const w = mount(BaseTabs, {
      props: { items, modelValue: 'fee', label: '구역' },
      attachTo: document.body,
    })
    await w.findAll('[role="tab"]')[2]!.trigger('keydown', { key: 'ArrowRight' })
    expect(w.emitted('update:modelValue')?.[0]).toEqual(['price'])
    await w.findAll('[role="tab"]')[2]!.trigger('keydown', { key: 'ArrowLeft' })
    expect(w.emitted('update:modelValue')?.[1]).toEqual(['holdings'])
  })

  it('Home은 첫 탭, End는 마지막 탭으로 옮긴다', async () => {
    const w = mount(BaseTabs, {
      props: { items, label: '기간', modelValue: items[1]!.value },
      attachTo: document.body,
    })
    await w.findAll('[role="tab"]')[1]!.trigger('keydown', { key: 'End' })
    expect(w.emitted('update:modelValue')?.at(-1)).toEqual([items.at(-1)!.value])
    await w.findAll('[role="tab"]')[1]!.trigger('keydown', { key: 'Home' })
    expect(w.emitted('update:modelValue')?.at(-1)).toEqual([items[0]!.value])
    w.unmount()
  })

  it('idPrefix를 넘기면 탭과 패널을 id·aria-controls로 잇는다', () => {
    const w = mount(BaseTabs, {
      props: { items, label: '기간', modelValue: items[0]!.value, idPrefix: 'period' },
    })
    const tab = w.findAll('[role="tab"]')[0]!
    expect(tab.attributes('id')).toBe(`period-tab-${items[0]!.value}`)
    expect(tab.attributes('aria-controls')).toBe(`period-panel-${items[0]!.value}`)
  })
})
