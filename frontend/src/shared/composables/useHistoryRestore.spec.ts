import { describe, expect, it } from 'vitest'
import { defineComponent, h } from 'vue'
import { flushPromises, mount } from '@vue/test-utils'
import { createMemoryHistory, createRouter, RouterView } from 'vue-router'
import { trackHistoryRestore, useHistoryEntryKey, useHistoryRestore } from './useHistoryRestore'

/** 화면이 setup에서 읽은 값을 차례로 모은다 */
async function setup() {
  const seen: string[] = []
  const keys: (symbol | undefined)[] = []
  const page = (name: string) =>
    defineComponent({
      setup() {
        seen.push(`${name}:${useHistoryRestore() ? '복원' : '새로'}`)
        keys.push(useHistoryEntryKey())
        return () => h('div', name)
      },
    })
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/etfs', component: page('목록') },
      { path: '/etf/:ticker', component: page('상세') },
    ],
  })
  trackHistoryRestore(router)
  await router.push('/etfs')
  mount(RouterView, { global: { plugins: [router] } })
  await flushPromises()
  return { router, seen, keys }
}

describe('useHistoryRestore', () => {
  it('같은 URL의 새 기록은 구분하고 뒤로·앞으로가기는 원래 기록 식별자를 복원한다', async () => {
    const { router, keys } = await setup()
    const first = keys.at(-1)
    await router.replace('/etfs?sort=totalFee,asc')
    await router.push('/etf/000001')
    await router.push('/etfs?sort=totalFee,asc')
    await flushPromises()
    const second = keys.at(-1)
    expect(first).toBeTypeOf('symbol')
    expect(second).not.toBe(first)
    router.back()
    await flushPromises()
    router.back()
    await flushPromises()
    expect(keys.at(-1)).toBe(first)
    router.forward()
    await flushPromises()
    router.forward()
    await flushPromises()
    expect(keys.at(-1)).toBe(second)
    router.back()
    await flushPromises()
    router.back()
    await flushPromises()
    await router.push('/etf/000002')
    await router.push('/etfs')
    await flushPromises()
    expect(keys.at(-1)).not.toBe(second)
  })

  it('처음 들어온 화면은 복원이 아니다', async () => {
    const { seen } = await setup()
    expect(seen).toEqual(['목록:새로'])
  })

  it('뒤로·앞으로가기로 온 화면은 복원이다', async () => {
    const { router, seen } = await setup()
    await router.push('/etf/000001')
    router.back()
    await flushPromises()
    router.forward()
    await flushPromises()
    expect(seen).toEqual(['목록:새로', '상세:새로', '목록:복원', '상세:복원'])
  })

  it('뒤로가기 뒤에 링크로 다시 들어오면 복원이 아니다', async () => {
    const { router, seen } = await setup()
    await router.push('/etf/000001')
    router.back()
    await flushPromises()
    await router.push('/etf/000002')
    await router.push('/etfs')
    await flushPromises()
    expect(seen.at(-1)).toBe('목록:새로')
  })

  it('라우터에 기록을 걸지 않았으면 복원이 아니다', async () => {
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        {
          path: '/etfs',
          component: defineComponent({
            setup: () => {
              const restored = useHistoryRestore()
              return () => h('div', restored ? '복원' : '새로')
            },
          }),
        },
      ],
    })
    await router.push('/etfs')
    const wrapper = mount(RouterView, { global: { plugins: [router] } })
    await flushPromises()
    expect(wrapper.text()).toBe('새로')
  })
})
