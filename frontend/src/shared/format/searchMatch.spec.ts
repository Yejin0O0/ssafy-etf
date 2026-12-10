import { describe, expect, it } from 'vitest'
import { findSearchMatch, isBlankSearch } from './searchMatch'

// 검색어 정규화는 서버와 같다: NFKC → 영문 소문자 → 모든 공백 제거 (MVP-S01 보충: 검색어 길이와 정규화)
describe('isBlankSearch', () => {
  it('빈 문자열과 공백만 있는 검색어는 비어 있다', () => {
    expect(isBlankSearch('')).toBe(true)
    expect(isBlankSearch(' \t　')).toBe(true)
  })

  it('글자가 하나라도 있으면 비어 있지 않다', () => {
    expect(isBlankSearch(' a ')).toBe(false)
  })
})

describe('findSearchMatch', () => {
  it('종목명에서 검색어와 일치하는 구간을 돌려준다', () => {
    expect(findSearchMatch('테스트ETF 미국배당', '미국')).toEqual({ start: 7, end: 9 })
  })

  it('대소문자가 달라도 일치한다', () => {
    expect(findSearchMatch('테스트ETF 미국', 'etf')).toEqual({ start: 3, end: 6 })
  })

  it('종목명의 공백을 건너뛰어 일치시키고, 원래 글자 구간을 돌려준다', () => {
    expect(findSearchMatch('테스트ETF 미국', 'etf미국')).toEqual({ start: 3, end: 9 })
  })

  it('전각 문자·전각 공백으로 입력해도 일치한다', () => {
    expect(findSearchMatch('테스트ETF 200', 'ＥＴＦ　２００')).toEqual({ start: 3, end: 10 })
  })

  it('자모 분리형 한글(macOS에서 붙여 넣은 글자)도 같은 글자로 일치한다', () => {
    const decomposed = '미국'.normalize('NFD')
    expect(findSearchMatch('테스트ETF 미국', decomposed)).toEqual({ start: 7, end: 9 })
    const name = `테스트ETF ${decomposed}`
    expect(findSearchMatch(name, '미국')).toEqual({ start: 7, end: name.length })
  })

  it('특수문자는 글자 그대로 비교한다', () => {
    expect(findSearchMatch('테스트ETF S&P500', 's&p')).toEqual({ start: 7, end: 10 })
    expect(findSearchMatch('테스트ETF SP500', 's&p')).toBeNull()
  })

  it('일치하지 않거나 검색어가 비어 있으면 null이다', () => {
    expect(findSearchMatch('테스트ETF', '채권')).toBeNull()
    expect(findSearchMatch('테스트ETF', '  ')).toBeNull()
  })
})
