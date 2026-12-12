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

  it('모르는 유형 코드면 없음(null)을 돌려준다', () => {
    expect(findProfileTypeContent('X-X-X')).toBeNull()
  })
})

const CODES = ['S-M-I', 'S-M-G', 'S-T-I', 'S-T-G', 'D-M-I', 'D-M-G', 'D-T-I', 'D-T-G']

// 테스트 콘텐츠 3절 표에서 유형 코드별 한마디·설명을 읽는다 (테스트는 frontend 폴더에서 돈다)
function readContentTable() {
  const doc = readFileSync(
    resolve(process.cwd(), '../docs/design/risk-profile-content.md'),
    'utf-8',
  )
  const rows = new Map<string, { tagline: string; description: string }>()
  for (const line of doc.split('\n')) {
    const match = line.match(/^\| `([SD]-[MT]-[IG])` \| [^|]+ \| ([^|]+) \| ([^|]+) \|/)
    if (match) rows.set(match[1]!, { tagline: match[2]!.trim(), description: match[3]!.trim() })
  }
  return rows
}

// 유형별 ETF 성격 안내 (#165). 한마디는 스타일 한 줄, 설명 마지막 문장은 세 기준에서 나온 ETF 성격이다
describe('유형별 ETF 성격 안내', () => {
  it('8유형 모두 콘텐츠 3절에 한마디·설명이 있고, 이 콘텐츠와 글자까지 같다', () => {
    const table = readContentTable()

    expect([...table.keys()].sort()).toEqual([...CODES].sort())
    for (const code of CODES) {
      const row = table.get(code)!
      expect(row.tagline).not.toBe('미정')
      expect(row.description).not.toBe('미정')
      expect(findProfileTypeContent(code)?.tagline).toBe(row.tagline)
      expect(findProfileTypeContent(code)?.description).toBe(row.description)
    }
  })

  it.each(CODES)(
    '%s 문구에 종목코드·운용사 상품명·적합성과 권유 표현이 없다 (ADR 0019)',
    (code) => {
      const content = findProfileTypeContent(code)!
      const copy = `${content.tagline} ${content.description}`

      expect(copy).not.toMatch(/\d{6}/)
      expect(copy).not.toMatch(/KODEX|TIGER|ACE|RISE|SOL|PLUS|HANARO|KIWOOM|KOSEF|ARIRANG|KBSTAR/)
      expect(copy).not.toMatch(/맞는|추천|적합|등급|안전한|위험한 사람/)
    },
  )

  // 세 기준의 판정값마다 ETF 성격을 같은 말로 적는다 (MVP-L03 일치 조건을 풀어 쓴 말)
  const AXIS_WORDS: Record<string, string> = {
    S: '출렁임이 작은 쪽을 먼저',
    D: '출렁임만으로 가리지 않고',
    M: '대표지수',
    T: '테마 ETF',
    I: '달마다 또는 석 달마다',
    G: '분배금이 없거나, 분배금을 다시 투자하거나 드물게 나눠 주는',
  }

  it.each(CODES)('%s 설명에는 세 기준 판정값의 ETF 성격이 모두 들어 있다', (code) => {
    const description = findProfileTypeContent(code)!.description!

    for (const side of code.split('-')) {
      expect(description).toContain(AXIS_WORDS[side])
    }
  })
})

// 공유 링크 미리보기(OG)는 BE 리소스의 유형 이름·한마디를 쓴다. 한쪽만 고치면 미리보기와 화면 이름이 달라진다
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

  it('BE profile-types.json의 한마디가 이 콘텐츠와 같다 (공유 링크 미리보기 OG 설명)', () => {
    const file = resolve(
      process.cwd(),
      '../backend/src/main/resources/riskprofile/profile-types.json',
    )
    const { types } = JSON.parse(readFileSync(file, 'utf-8')) as {
      types: Record<string, { tagline: string | null }>
    }

    for (const [code, { tagline }] of Object.entries(types)) {
      expect(tagline).toBe(findProfileTypeContent(code)?.tagline)
    }
  })
})
