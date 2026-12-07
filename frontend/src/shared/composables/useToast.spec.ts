import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { useToast } from './useToast'

describe('useToast', () => {
  beforeEach(() => vi.useFakeTimers())
  afterEach(() => {
    useToast().clear()
    vi.useRealTimers()
  })

  it('show로 띄운 토스트가 목록에 들어간다', () => {
    const t = useToast()
    t.show('관심 ETF에서 뺐어요')
    expect(t.toasts.value.map((x) => x.message)).toEqual(['관심 ETF에서 뺐어요'])
  })

  it('기본 4초 뒤에 사라진다', () => {
    const t = useToast()
    t.show('저장했어요')
    vi.advanceTimersByTime(3999)
    expect(t.toasts.value).toHaveLength(1)
    vi.advanceTimersByTime(1)
    expect(t.toasts.value).toHaveLength(0)
  })

  it('되돌리기 같은 행동을 누르면 콜백을 부르고 바로 닫는다', () => {
    const t = useToast()
    const undo = vi.fn<() => void>()
    t.show('관심 ETF에서 뺐어요', { action: { label: '되돌리기', onClick: undo } })
    t.runAction(t.toasts.value[0]!.id)
    expect(undo).toHaveBeenCalledOnce()
    expect(t.toasts.value).toHaveLength(0)
  })

  it('행동이 있는 토스트는 기본 6초 동안 보인다 (누를 시간을 준다)', () => {
    const t = useToast()
    t.show('뺐어요', { action: { label: '되돌리기', onClick: () => {} } })
    vi.advanceTimersByTime(5999)
    expect(t.toasts.value).toHaveLength(1)
    vi.advanceTimersByTime(1)
    expect(t.toasts.value).toHaveLength(0)
  })

  it('한 번에 최대 3개만 남기고 오래된 것부터 뺀다', () => {
    const t = useToast()
    for (const m of ['1', '2', '3', '4']) t.show(m)
    expect(t.toasts.value.map((x) => x.message)).toEqual(['2', '3', '4'])
  })

  it('어느 컴포넌트에서 불러도 같은 목록을 쓴다', () => {
    useToast().show('a')
    expect(useToast().toasts.value).toHaveLength(1)
  })

  // WCAG 2.2.1: 사용자가 읽거나 누르는 동안에는 사라지지 않는다
  it('pause하면 멈추고, resume하면 남은 시간만큼 더 보인다', () => {
    const t = useToast()
    const id = t.show('뺐어요', { action: { label: '되돌리기', onClick: () => {} } })
    vi.advanceTimersByTime(5000)
    t.pause(id)
    vi.advanceTimersByTime(60000)
    expect(t.toasts.value).toHaveLength(1)
    t.resume(id)
    vi.advanceTimersByTime(999)
    expect(t.toasts.value).toHaveLength(1)
    vi.advanceTimersByTime(1)
    expect(t.toasts.value).toHaveLength(0)
  })
})
