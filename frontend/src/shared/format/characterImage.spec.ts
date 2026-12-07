import { describe, expect, it } from 'vitest'
import { getCharacterImage } from './characterImage'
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

  it('알 수 없는 코드면 peek 이미지를 반환한다', () => {
    expect(getCharacterImage('X-X-X')).toBe(peekLine)
  })
})
