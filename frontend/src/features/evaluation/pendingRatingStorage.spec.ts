import { afterEach, describe, expect, it, vi } from 'vitest'

import {
  clearPendingRating,
  peekPendingRatingTicker,
  savePendingRating,
  takePendingRating,
} from './pendingRatingStorage'

const KEY = 'etf.pendingRating'

afterEach(() => {
  vi.unstubAllGlobals()
  sessionStorage.clear()
  vi.restoreAllMocks()
})

describe('로그인 뒤 이어서 반영할 평가 선택 (#239)', () => {
  it('저장한 선택을 같은 ETF로 한 번만 꺼낸다. 꺼내면 지워진다', () => {
    savePendingRating({ ticker: '000000', choice: 'LIKE' })

    expect(takePendingRating('000000')).toBe('LIKE')
    expect(takePendingRating('000000')).toBeNull()
    expect(sessionStorage.getItem(KEY)).toBeNull()
  })

  it('저장한 적이 없으면 없음이다', () => {
    expect(takePendingRating('000000')).toBeNull()
  })

  it('보관한 값이 깨졌거나 모양이 다르면 없음이고, 지운다', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    sessionStorage.setItem(KEY, '{깨진 값')
    expect(takePendingRating('000000')).toBeNull()
    expect(sessionStorage.getItem(KEY)).toBeNull()

    for (const value of [
      { ticker: '000000', choice: 'NONE' },
      { ticker: '000000', choice: 'SOSO' },
      { ticker: '', choice: 'LIKE' },
      { ticker: 1, choice: 'LIKE' },
      { choice: 'LIKE' },
      'LIKE',
      null,
    ]) {
      sessionStorage.setItem(KEY, JSON.stringify(value))
      expect(takePendingRating('000000')).toBeNull()
      expect(sessionStorage.getItem(KEY)).toBeNull()
    }
  })

  it('다른 ETF로 꺼내면 반영하지 않고 지운다', () => {
    savePendingRating({ ticker: '000000', choice: 'DISLIKE' })

    expect(takePendingRating('111111')).toBeNull()
    expect(sessionStorage.getItem(KEY)).toBeNull()
    expect(takePendingRating('000000')).toBeNull()
  })

  it('새로 저장하면 앞의 선택을 대체한다', () => {
    savePendingRating({ ticker: '000000', choice: 'LIKE' })
    savePendingRating({ ticker: '111111', choice: 'DISLIKE' })

    expect(takePendingRating('000000')).toBeNull()
  })

  it('지우면 꺼낼 것이 없다', () => {
    savePendingRating({ ticker: '000000', choice: 'LIKE' })
    clearPendingRating()

    expect(takePendingRating('000000')).toBeNull()
  })

  it('지우지 않고 어느 ETF의 선택인지만 읽을 수 있다', () => {
    expect(peekPendingRatingTicker()).toBeNull()
    savePendingRating({ ticker: '000000', choice: 'LIKE' })

    expect(peekPendingRatingTicker()).toBe('000000')
    expect(takePendingRating('000000')).toBe('LIKE')
  })

  it('저장소가 막혔으면 저장은 던지지 않고, 꺼내기·지우기는 없음이다', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    vi.stubGlobal('sessionStorage', {
      getItem: () => {
        throw new Error('blocked')
      },
      setItem: () => {
        throw new Error('blocked')
      },
      removeItem: () => {
        throw new Error('blocked')
      },
    })

    expect(() => savePendingRating({ ticker: '000000', choice: 'LIKE' })).not.toThrow()
    expect(takePendingRating('000000')).toBeNull()
    expect(peekPendingRatingTicker()).toBeNull()
    expect(() => clearPendingRating()).not.toThrow()
  })
})
