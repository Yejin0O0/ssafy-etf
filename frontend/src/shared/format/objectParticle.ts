const HANGUL_FIRST = 0xac00
const HANGUL_LAST = 0xd7a3
/** 끝소리에 받침이 있는 숫자: 0(영·십·백·천), 1(일), 3(삼), 6(육), 7(칠), 8(팔) */
const DIGITS_WITH_FINAL = '013678'
/** 알파벳 이름의 끝소리에 받침이 있는 글자: L(엘), M(엠), N(엔), R(알) */
const LETTERS_WITH_FINAL = 'LMNR'

/**
 * 앞말에 붙일 목적격 조사 '을' 또는 '를'. 끝 기호(괄호·공백 등)는 건너뛰고 마지막 한글·숫자·영문의 끝소리로 고른다.
 * 숫자는 읽는 소리, 영문은 알파벳 이름(KOSPI → '피')으로 읽는다. 읽을 글자가 없으면 '을'이다.
 */
export function objectParticle(word: string): '을' | '를' {
  const last = [...word].reverse().find((ch) => /[0-9A-Za-z\uAC00-\uD7A3]/.test(ch))
  if (last === undefined) return '을'
  const code = last.charCodeAt(0)
  if (code >= HANGUL_FIRST && code <= HANGUL_LAST) {
    return (code - HANGUL_FIRST) % 28 === 0 ? '를' : '을'
  }
  if (/[0-9]/.test(last)) return DIGITS_WITH_FINAL.includes(last) ? '을' : '를'
  return LETTERS_WITH_FINAL.includes(last.toUpperCase()) ? '을' : '를'
}
