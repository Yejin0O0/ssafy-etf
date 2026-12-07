import { afterEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { nextTick } from 'vue'

import { useToast } from '@/shared/composables/useToast'

import BaseToastHost from './BaseToastHost.vue'

describe('BaseToastHost', () => {
  afterEach(() => useToast().clear())

  it('토스트를 status 영역(aria-live)에 그린다', async () => {
    const w = mount(BaseToastHost)
    useToast().show('저장했어요')
    await nextTick()
    expect(w.get('[role="status"]').attributes('aria-live')).toBe('polite')
    expect(w.text()).toContain('저장했어요')
  })

  it('행동 버튼을 누르면 콜백을 부르고 토스트가 사라진다', async () => {
    const w = mount(BaseToastHost)
    const undo = vi.fn<() => void>()
    useToast().show('관심 ETF에서 뺐어요', { action: { label: '되돌리기', onClick: undo } })
    await nextTick()
    await w.get('button').trigger('click')
    expect(undo).toHaveBeenCalledOnce()
    expect(w.text()).not.toContain('관심 ETF에서 뺐어요')
  })

  it('마우스를 올리거나 포커스가 들어가 있는 동안에는 사라지지 않는다', async () => {
    vi.useFakeTimers()
    const w = mount(BaseToastHost)
    useToast().show('관심 ETF에서 뺐어요', { action: { label: '되돌리기', onClick: () => {} } })
    await nextTick()
    const toast = w.get('[data-toast]')
    await toast.trigger('mouseenter')
    vi.advanceTimersByTime(10000)
    await toast.trigger('focusin')
    await toast.trigger('mouseleave')
    vi.advanceTimersByTime(10000)
    await nextTick()
    expect(w.text()).toContain('관심 ETF에서 뺐어요')
    await toast.trigger('focusout')
    vi.advanceTimersByTime(6000)
    await nextTick()
    expect(useToast().toasts.value).toHaveLength(0)
    vi.useRealTimers()
  })
})
