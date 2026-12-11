import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import RiskProfileSubmitLoading from './RiskProfileSubmitLoading.vue'
import type { RiskProfileResult } from '../types'

const result: RiskProfileResult = {
  resultId: null,
  profileType: 'D-T-G',
  investmentPeriod: '3년+',
  interestTopic: '반도체',
  riskLimit: 1,
  questionVersion: 1,
  axes: [
    { axis: 'SWING', side: 'D', reason: null },
    { axis: 'BASKET', side: 'T', reason: null },
    { axis: 'PAYOUT', side: 'G', reason: null },
  ],
}

beforeEach(() => vi.useFakeTimers())
afterEach(() => vi.useRealTimers())

const lines = (w: ReturnType<typeof mount>) =>
  w.findAll('li').map((li) => `${li.get('span').text()} ${li.get('b').text()}`)

describe('RiskProfileSubmitLoading (제출 로딩)', () => {
  it('결과를 받기 전에는 안내만 보이고 끝나지 않는다', async () => {
    const w = mount(RiskProfileSubmitLoading, { props: { result: null } })
    await vi.runAllTimersAsync()
    expect(w.text()).toContain('답을 정리하고 있어요')
    expect(lines(w)).toEqual([])
    expect(w.emitted('done')).toBeUndefined()
  })

  it('결과를 받으면 세 기준의 판정을 응답 값으로 한 줄씩 보여 준 뒤 한 번 끝난다', async () => {
    const w = mount(RiskProfileSubmitLoading, { props: { result: null } })
    await w.setProps({ result })

    await vi.advanceTimersByTimeAsync(300)
    expect(lines(w)).toEqual(['가격이 출렁일 때 느긋'])
    expect(w.emitted('done')).toBeUndefined()

    await vi.runAllTimersAsync()
    expect(lines(w)).toEqual([
      '가격이 출렁일 때 느긋',
      '담는 방식 콕 집어서',
      '받는 방식 모아서 크게',
    ])
    expect(w.emitted('done')).toHaveLength(1)
  })

  it('모르는 기준이 와도 서버 값으로 보여 주고 끝난다', async () => {
    const unknown = { ...result, axes: [{ axis: 'NEW', side: 'X', reason: null }] }
    const w = mount(RiskProfileSubmitLoading, {
      props: { result: unknown as unknown as RiskProfileResult },
    })
    await vi.runAllTimersAsync()
    expect(lines(w)).toEqual(['NEW X'])
    expect(w.emitted('done')).toHaveLength(1)
  })
})
