import { describe, expect, it } from 'vitest'
import { normalizePageParam, toApiPage } from './usePageParam'

describe('normalizePageParam', () => {
  it('page 파라미터가 없으면 1을 반환한다', () => {
    expect(normalizePageParam(undefined)).toBe(1)
  })

  it('숫자가 아니면 1을 반환한다', () => {
    expect(normalizePageParam('abc')).toBe(1)
  })

  it('1보다 작으면 1을 반환한다', () => {
    expect(normalizePageParam('0')).toBe(1)
    expect(normalizePageParam('-1')).toBe(1)
  })

  it('유효한 페이지 번호를 그대로 반환한다', () => {
    expect(normalizePageParam('2')).toBe(2)
  })
})

describe('toApiPage', () => {
  it('화면 페이지 번호 1은 API page 0이다', () => {
    expect(toApiPage(1)).toBe(0)
  })

  it('화면 페이지 번호 2는 API page 1이다', () => {
    expect(toApiPage(2)).toBe(1)
  })
})
