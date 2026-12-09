import { beforeEach, describe, expect, it } from 'vitest'
import { allowedReturnPath, storeReturnTo, takeReturnTo } from './returnTo'

beforeEach(() => sessionStorage.clear())

describe('카카오에 다녀오는 동안의 돌아갈 곳', () => {
  it('보관한 돌아갈 곳을 한 번만 꺼낸다', () => {
    storeReturnTo('/me')

    expect(takeReturnTo()).toBe('/me')
    expect(takeReturnTo()).toBeNull()
  })

  it.each(['https://example.com', '//example.com', '/communityx', undefined])(
    '허용하지 않는 값은 보관하지 않고 앞의 값도 지운다: %s',
    (value) => {
      storeReturnTo('/me')
      storeReturnTo(value)

      expect(takeReturnTo()).toBeNull()
    },
  )

  it('저장소의 값이 바뀌어 있어도 허용하지 않는 주소는 돌려주지 않는다', () => {
    storeReturnTo('/me')
    sessionStorage.setItem(sessionStorage.key(0)!, 'https://example.com')

    expect(takeReturnTo()).toBeNull()
    expect(allowedReturnPath('/community?page=2')).toBe('/community?page=2')
  })
})
