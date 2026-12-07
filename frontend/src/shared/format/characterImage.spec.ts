import { describe, expect, it } from 'vitest'
import { getCharacterImage, getCharacterTypeName } from './characterImage'
import peekLine from '@/assets/characters/peek-line.webp'

describe('getCharacterImage', () => {
  const TYPES = ['S-M-I', 'S-M-G', 'S-T-I', 'S-T-G', 'D-M-I', 'D-M-G', 'D-T-I', 'D-T-G'] as const

  it('8개 유형 코드가 각각 다른 이미지를 반환한다', () => {
    const images = TYPES.map((t) => getCharacterImage(t))
    const unique = new Set(images)
    expect(unique.size).toBe(8)
  })

  it.each(TYPES)('%s는 peek가 아닌 이미지를 반환한다', (type) => {
    expect(getCharacterImage(type)).not.toBe(peekLine)
  })

  it('null이면 peek 이미지를 반환한다', () => {
    expect(getCharacterImage(null)).toBe(peekLine)
  })

  it('undefined이면 peek 이미지를 반환한다', () => {
    expect(getCharacterImage(undefined)).toBe(peekLine)
  })

  it('알 수 없는 코드면 peek 이미지를 반환한다', () => {
    expect(getCharacterImage('X-X-X')).toBe(peekLine)
  })
})

describe('getCharacterTypeName', () => {
  const TYPE_NAMES = [
    ['S-M-I', '차곡차곡 수집가'],
    ['S-M-G', '느린 완성가'],
    ['S-T-I', '꼼꼼한 단골'],
    ['S-T-G', '한 우물 연구가'],
    ['D-M-I', '여유로운 수집가'],
    ['D-M-G', '오래가는 여행자'],
    ['D-T-I', '취향 있는 단골'],
    ['D-T-G', '느긋한 탐험가'],
  ] as const

  it.each(TYPE_NAMES)('%s는 "%s"를 반환한다', (type, name) => {
    expect(getCharacterTypeName(type)).toBe(name)
  })

  it('null이면 "아직 투자 스타일을 몰라요"를 반환한다', () => {
    expect(getCharacterTypeName(null)).toBe('아직 투자 스타일을 몰라요')
  })

  it('undefined이면 "아직 투자 스타일을 몰라요"를 반환한다', () => {
    expect(getCharacterTypeName(undefined)).toBe('아직 투자 스타일을 몰라요')
  })

  it('알 수 없는 코드면 "아직 투자 스타일을 몰라요"를 반환한다', () => {
    expect(getCharacterTypeName('X-X-X')).toBe('아직 투자 스타일을 몰라요')
  })
})
