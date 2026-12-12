import { describe, expect, it } from 'vitest'
import { findProfileTypeContent } from './profileTypeContent'
import {
  SHARE_IMAGE_HEIGHT,
  SHARE_IMAGE_WIDTH,
  shareImageFileName,
  shareImageLayout,
} from './shareImage'

const TYPE_CODES = ['S-M-I', 'S-M-G', 'S-T-I', 'S-T-G', 'D-M-I', 'D-M-G', 'D-T-I', 'D-T-G']
const HOST = 'etf-guide.test'

const texts = (profileType: string) =>
  shareImageLayout(profileType, HOST)!.flatMap((step) => (step.kind === 'text' ? [step.text] : []))

describe('결과 이미지 내용 (MVP-T07)', () => {
  it('세로형 1080×1920이다', () => {
    expect(SHARE_IMAGE_WIDTH).toBe(1080)
    expect(SHARE_IMAGE_HEIGHT).toBe(1920)
  })

  it('그 유형의 이름·한마디·서비스 주소를 담는다', () => {
    expect(texts('S-T-I')).toEqual(
      expect.arrayContaining(['꼼꼼한 단골', '잘 아는 분야에서 조심스럽게 받아요', HOST]),
    )
  })

  it('그림 → 이름 → 한마디 → 서비스 주소 순서로 위에서 아래로 놓는다', () => {
    const steps = shareImageLayout('S-T-I', HOST)!
    const yOf = (match: (s: (typeof steps)[number]) => boolean) => steps.find(match)!.y
    const image = yOf((s) => s.kind === 'image')
    const name = yOf((s) => s.kind === 'text' && s.text === '꼼꼼한 단골')
    const tagline = yOf((s) => s.kind === 'text' && s.text === '잘 아는 분야에서 조심스럽게 받아요')
    const host = yOf((s) => s.kind === 'text' && s.text === HOST)
    expect(image).toBeLessThan(name)
    expect(name).toBeLessThan(tagline)
    expect(tagline).toBeLessThan(host)
    expect(host).toBeLessThan(SHARE_IMAGE_HEIGHT)
  })

  it('모든 요소가 이미지 안에 놓인다', () => {
    for (const step of shareImageLayout('D-M-I', HOST)!) {
      expect(step.y).toBeGreaterThanOrEqual(0)
      expect(step.y).toBeLessThanOrEqual(SHARE_IMAGE_HEIGHT)
    }
  })

  it('모르는 유형 코드면 이미지를 만들지 않는다', () => {
    expect(shareImageLayout('X-X-X', HOST)).toBeNull()
  })

  it('파일 이름은 유형 코드.png다', () => {
    expect(shareImageFileName('S-T-I')).toBe('S-T-I.png')
  })
})

describe('8유형 모두 이미지가 있다 (MVP-T07)', () => {
  it.each(TYPE_CODES)('%s는 유형 그림과 이름이 들어간 이미지를 만든다', (code) => {
    const content = findProfileTypeContent(code)!
    const steps = shareImageLayout(code, HOST)!
    expect(steps).toContainEqual(expect.objectContaining({ kind: 'image', src: content.image }))
    expect(texts(code)).toContain(content.name)
    expect(texts(code)).toContain(HOST)
  })
})
