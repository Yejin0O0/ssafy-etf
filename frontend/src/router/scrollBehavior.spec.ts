import { describe, expect, it } from 'vitest'
import type { RouteLocationNormalized } from 'vue-router'
import { scrollBehavior } from './scrollBehavior'

const at = (path: string, query: Record<string, string> = {}) =>
  ({ path, query, hash: '' }) as RouteLocationNormalized

describe('scrollBehavior', () => {
  it('뒤로·앞으로가기면 떠날 때의 스크롤 위치로 돌아간다', () => {
    expect(scrollBehavior(at('/etfs'), at('/etf/000001'), { left: 0, top: 1800 })).toEqual({
      left: 0,
      top: 1800,
    })
  })

  it('다른 화면으로 새로 이동하면 맨 위에서 시작한다', () => {
    expect(scrollBehavior(at('/etf/000001'), at('/etfs'), null)).toEqual({ top: 0 })
  })

  it('같은 화면에서 쿼리만 바뀌면(정렬 변경) 스크롤을 옮기지 않는다', () => {
    expect(scrollBehavior(at('/etfs', { sort: 'totalFee,asc' }), at('/etfs'), null)).toBe(false)
  })
})
