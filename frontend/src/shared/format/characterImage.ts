import dMG from '@/assets/characters/d-m-g.webp'
import dMI from '@/assets/characters/d-m-i.webp'
import dTG from '@/assets/characters/d-t-g.webp'
import dTI from '@/assets/characters/d-t-i.webp'
import sMG from '@/assets/characters/s-m-g.webp'
import sMI from '@/assets/characters/s-m-i.webp'
import sTG from '@/assets/characters/s-t-g.webp'
import sTI from '@/assets/characters/s-t-i.webp'
import peekLine from '@/assets/characters/peek-line.webp'

const CHARACTER_IMAGES: Record<string, string> = {
  'S-M-I': sMI,
  'S-M-G': sMG,
  'S-T-I': sTI,
  'S-T-G': sTG,
  'D-M-I': dMI,
  'D-M-G': dMG,
  'D-T-I': dTI,
  'D-T-G': dTG,
}

const CHARACTER_TYPE_NAMES: Record<string, string> = {
  'S-M-I': '차곡차곡 수집가',
  'S-M-G': '느린 완성가',
  'S-T-I': '꼼꼼한 단골',
  'S-T-G': '한 우물 연구가',
  'D-M-I': '여유로운 수집가',
  'D-M-G': '오래가는 여행자',
  'D-T-I': '취향 있는 단골',
  'D-T-G': '느긋한 탐험가',
}

/** 투자 스타일 유형 코드로 캐릭터 이미지를 반환한다. 결과 없음(null/undefined)이나 알 수 없는 코드는 peek 이미지. */
export function getCharacterImage(characterType: string | null | undefined): string {
  if (!characterType) return peekLine
  return CHARACTER_IMAGES[characterType] ?? peekLine
}

/** 투자 스타일 유형 코드로 툴팁용 이름을 반환한다. 결과 없음(null/undefined)이나 알 수 없는 코드는 '아직 투자 스타일을 몰라요'. */
export function getCharacterTypeName(characterType: string | null | undefined): string {
  if (!characterType) return '아직 투자 스타일을 몰라요'
  return CHARACTER_TYPE_NAMES[characterType] ?? '아직 투자 스타일을 몰라요'
}
