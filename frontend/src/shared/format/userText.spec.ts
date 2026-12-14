import { describe, expect, it } from 'vitest'
import { normalizeUserText, userTextLength } from './userText'

// MVP-C03·C04·C07·C08 공통 글자 수와 공백 처리. BE UserTextTest와 같은 예시를 쓴다
const FAMILY = '👨‍👩‍👧‍👦'

describe('normalizeUserText', () => {
  it('CRLF와 CR은 LF로 바꾸고 가운데 공백·줄바꿈은 남긴다', () => {
    expect(normalizeUserText('가\r\n나\r다  라\n\n마')).toBe('가\n나\n다  라\n\n마')
  })

  it('앞뒤의 Unicode White_Space를 지운다. JS trim()이 남기는 NEL과 Java strip()이 남기는 NBSP·U+202F도 지운다', () => {
    expect(normalizeUserText(' \t\r\n　  \u0085제목\u0085  　\n ')).toBe('제목')
  })

  it('앞뒤의 BOM·U+001F·제로폭 공백은 White_Space가 아니라 남긴다', () => {
    expect(normalizeUserText('﻿\u001f​제목​\u001f﻿')).toBe('﻿\u001f​제목​\u001f﻿')
  })

  it('앞뒤에서 지우는 문자는 모든 코드 포인트에서 Unicode White_Space와 같다', () => {
    const whiteSpace = /^\p{White_Space}$/u
    const mismatches: string[] = []
    for (let codePoint = 0; codePoint <= 0x10ffff; codePoint++) {
      if (codePoint >= 0xd800 && codePoint <= 0xdfff) continue
      const char = String.fromCodePoint(codePoint)
      // CR은 LF로 바뀐 뒤 지워진다
      const expected = whiteSpace.test(char) ? 'x' : `${char}x${char}`
      if (normalizeUserText(`${char}x${char}`) !== expected) {
        mismatches.push(`U+${codePoint.toString(16)}`)
      }
    }
    expect(mismatches).toEqual([])
  })

  it('가운데 공백이 아주 많아도 바로 끝난다 (양 끝만 한 번씩 훑는다)', () => {
    const value = `x${' '.repeat(200_000)}x`
    const start = performance.now()
    expect(normalizeUserText(value)).toBe(value)
    expect(performance.now() - start).toBeLessThan(100)
  })

  it('공백만 있으면 빈 값이 된다', () => {
    expect(normalizeUserText(' 　\r\n ')).toBe('')
  })
})

describe('userTextLength', () => {
  it('코드 포인트로 센다: 가49+😀는 50, 가50+😀는 51, 가44+가족 이모지는 51', () => {
    expect(userTextLength('가'.repeat(49) + '😀')).toBe(50)
    expect(userTextLength('가'.repeat(50) + '😀')).toBe(51)
    expect(userTextLength('가'.repeat(44) + FAMILY)).toBe(51)
  })

  it('줄바꿈을 LF로 바꾼 뒤 센다: CRLF는 1자다', () => {
    expect(userTextLength(normalizeUserText('가'.repeat(1000) + '\r\n' + '나'.repeat(999)))).toBe(
      2000,
    )
  })
})
