import { describe, expect, it } from 'vitest'
import { buildSharedScreenPath, buildSharePath, readSharedResult, toChannel } from './shareLink'

// 공유 링크의 값은 테스트 콘텐츠 6절 코드다 (MVP-T08·T09 보충)
const RESULT = {
  profileType: 'S-M-I',
  investmentPeriod: '1년 안',
  interestTopic: 'AI·기술',
  resultId: '00000000-0000-4000-8000-0000000000aa',
}

function queryOf(path: string) {
  return new URL(path, 'http://localhost').searchParams
}

describe('buildSharePath', () => {
  it('결과로 /share/{유형코드}?period=&topic=&ref= 링크를 만든다', () => {
    expect(buildSharePath(RESULT, 'share')).toBe('/share/S-M-I?period=lt1y&topic=ai&ref=share')
  })

  it.each([
    ['1년 안', 'lt1y'],
    ['1~3년', '1to3y'],
    ['3년+', 'gt3y'],
  ])('투자 기간 %s는 코드 %s다', (period, code) => {
    const path = buildSharePath({ ...RESULT, investmentPeriod: period }, 'copy')
    expect(queryOf(path).get('period')).toBe(code)
  })

  it.each([
    ['반도체', 'semiconductor'],
    ['AI·기술', 'ai'],
    ['2차전지', 'battery'],
    ['상관없음', 'any'],
  ])('관심 분야 %s는 코드 %s다', (topic, code) => {
    const path = buildSharePath({ ...RESULT, interestTopic: topic }, 'copy')
    expect(queryOf(path).get('topic')).toBe(code)
  })

  it('링크에는 유형 코드·period·topic·ref만 있고 resultId·답변·회원 정보가 없다', () => {
    const path = buildSharePath(RESULT, 'copy')
    expect(new URL(path, 'http://localhost').pathname).toBe('/share/S-M-I')
    expect([...queryOf(path).keys()]).toEqual(['period', 'topic', 'ref'])
    expect(path).not.toContain(RESULT.resultId)
  })

  it('코드 표에 없는 투자 기간·관심 분야는 그 쿼리를 뺀다', () => {
    const path = buildSharePath(
      { ...RESULT, investmentPeriod: '5년', interestTopic: '바이오' },
      'share',
    )
    expect(path).toBe('/share/S-M-I?ref=share')
  })
})

describe('buildSharedScreenPath', () => {
  it('미리 보기용 공유 화면 경로에는 ref 대신 미리보기 표시가 붙는다', () => {
    expect(buildSharedScreenPath(RESULT)).toBe('/test/shared/S-M-I?period=lt1y&topic=ai&preview=1')
  })
})

describe('readSharedResult', () => {
  it('유형 코드와 period·topic 코드를 화면에 쓸 표시 이름으로 바꾼다', () => {
    expect(
      readSharedResult('D-T-G', { period: 'gt3y', topic: 'semiconductor', ref: 'copy' }),
    ).toEqual({
      profileType: 'D-T-G',
      investmentPeriod: '3년+',
      interestTopic: '반도체',
    })
  })

  it('모르는 period나 topic은 그 태그만 빼고 나머지는 그대로 둔다', () => {
    expect(readSharedResult('S-M-I', { period: '10y', topic: 'ai' })).toEqual({
      profileType: 'S-M-I',
      investmentPeriod: null,
      interestTopic: 'AI·기술',
    })
    expect(readSharedResult('S-M-I', {})).toEqual({
      profileType: 'S-M-I',
      investmentPeriod: null,
      interestTopic: null,
    })
  })

  it('잘못된 유형 코드는 null이다', () => {
    expect(readSharedResult('X-Y-Z', { period: 'lt1y' })).toBeNull()
    expect(readSharedResult(undefined, {})).toBeNull()
  })

  it('쿼리 값이 여러 개로 오면 모르는 값으로 본다', () => {
    expect(readSharedResult('S-M-I', { period: ['lt1y', 'gt3y'] })?.investmentPeriod).toBeNull()
  })
})

describe('toChannel', () => {
  it('ref는 share·copy만 유입 채널로 받는다', () => {
    expect(toChannel('share')).toBe('share')
    expect(toChannel('copy')).toBe('copy')
  })

  it('ref가 없거나 모르는 값이면 유입 채널은 없음이다', () => {
    expect(toChannel(undefined)).toBeNull()
    expect(toChannel('kakao')).toBeNull()
    expect(toChannel(['share'])).toBeNull()
  })
})
