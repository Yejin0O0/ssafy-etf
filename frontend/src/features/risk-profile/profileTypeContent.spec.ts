import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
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

// 공유 링크 미리보기(OG)는 BE 리소스의 유형 이름을 쓴다. 한쪽만 고치면 미리보기와 화면 이름이 달라진다
describe('BE 유형 이름 리소스', () => {
  it('BE profile-types.json의 유형 코드와 이름이 이 콘텐츠와 같다', () => {
    // 테스트는 frontend 폴더에서 돈다
    const file = resolve(
      process.cwd(),
      '../backend/src/main/resources/riskprofile/profile-types.json',
    )
    const { types } = JSON.parse(readFileSync(file, 'utf-8')) as {
      types: Record<string, { name: string }>
    }

    expect(Object.keys(types)).toHaveLength(8)
    for (const [code, { name }] of Object.entries(types)) {
      expect(findProfileTypeContent(code)?.name).toBe(name)
    }
  })
})
