import { describe, expect, it } from 'vitest'
import { findProfileTypeContent } from './profileTypeContent'

// 유형 이름·한마디·설명은 테스트 콘텐츠 3절을 따른다
describe('findProfileTypeContent', () => {
  it.each([
    ['S-M-I', '차곡차곡 수집가'],
    ['S-M-G', '느린 완성가'],
    ['S-T-I', '꼼꼼한 단골'],
    ['S-T-G', '한 우물 연구가'],
    ['D-M-I', '여유로운 수집가'],
    ['D-M-G', '오래가는 여행자'],
    ['D-T-I', '취향 있는 단골'],
    ['D-T-G', '느긋한 탐험가'],
  ])('유형 코드 %s는 콘텐츠 3절의 이름 %s를 돌려준다', (code, name) => {
    expect(findProfileTypeContent(code)?.name).toBe(name)
  })

  it('콘텐츠에서 미정인 한마디·설명은 빈 문자열이 아니라 없음(null)이다', () => {
    const content = findProfileTypeContent('S-M-I')
    expect(content?.tagline).toBeNull()
    expect(content?.description).toBeNull()
  })

  it('모르는 유형 코드면 없음(null)을 돌려준다', () => {
    expect(findProfileTypeContent('X-X-X')).toBeNull()
  })
})
