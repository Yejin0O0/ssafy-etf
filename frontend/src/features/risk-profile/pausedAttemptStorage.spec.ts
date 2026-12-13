import { afterEach, describe, expect, it, vi } from 'vitest'
import { savePausedAttempt, takePausedAttempt, type PausedAttempt } from './pausedAttemptStorage'

const attempt: PausedAttempt = {
  attemptId: '00000000-0000-4000-8000-0000000000b1',
  questionVersion: 3,
  answers: { q01: 'q01-1', q02: 'q02-2' },
  index: 10,
  entry: { entryPath: 'share', channel: 'copy' },
}

afterEach(() => {
  vi.unstubAllGlobals()
  sessionStorage.clear()
  vi.restoreAllMocks()
})

describe('남겨 둔 시도 (#190)', () => {
  it('남겨 둔 시도를 같은 탭에서 한 번만 꺼낸다', () => {
    savePausedAttempt(attempt)

    expect(takePausedAttempt()).toEqual(attempt)
    expect(takePausedAttempt()).toBeNull()
  })

  it('남겨 둔 적이 없으면 없음이다', () => {
    expect(takePausedAttempt()).toBeNull()
  })

  it('보관한 값이 깨졌거나 모양이 다르면 없음이고, 지운다', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    sessionStorage.setItem('riskProfile.pausedAttempt', '{깨진 값')
    expect(takePausedAttempt()).toBeNull()

    sessionStorage.setItem(
      'riskProfile.pausedAttempt',
      JSON.stringify({ ...attempt, answers: { q01: 1 } }),
    )
    expect(takePausedAttempt()).toBeNull()
    expect(sessionStorage.getItem('riskProfile.pausedAttempt')).toBeNull()

    sessionStorage.setItem('riskProfile.pausedAttempt', JSON.stringify({ ...attempt, index: -1 }))
    expect(takePausedAttempt()).toBeNull()

    const { entry: _, ...noEntry } = attempt
    sessionStorage.setItem('riskProfile.pausedAttempt', JSON.stringify(noEntry))
    expect(takePausedAttempt()).toBeNull()
  })

  it('저장소가 막혔으면 꺼낼 때 없음이다', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    const blocked = () => {
      throw new DOMException('blocked', 'SecurityError')
    }
    vi.stubGlobal('sessionStorage', { getItem: blocked, setItem: blocked, removeItem: blocked })

    expect(takePausedAttempt()).toBeNull()
  })

  it('저장소에 쓰지 못하면 던진다', () => {
    vi.stubGlobal('sessionStorage', {
      setItem: () => {
        throw new DOMException('full', 'QuotaExceededError')
      },
    })

    expect(() => savePausedAttempt(attempt)).toThrow('full')
  })
})
