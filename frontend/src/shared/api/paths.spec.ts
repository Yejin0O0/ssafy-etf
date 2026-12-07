import { describe, expect, it } from 'vitest'

import { apiPath } from './paths'

describe('apiPath', () => {
  it('명세에 있는 경로를 그대로 돌려준다', () => {
    expect(apiPath('get', '/api/v1/health')).toBe('/api/v1/health')
  })

  it('{자리}를 값으로 채우고 인코딩한다', () => {
    // 경로 변수가 있는 API가 아직 없어 타입 검사를 우회한다
    const path = '/api/v1/etfs/{ticker}' as Parameters<typeof apiPath<'get'>>[1]

    expect(apiPath('get', path, { ticker: 'A 1/2' })).toBe('/api/v1/etfs/A%201%2F2')
  })
})
