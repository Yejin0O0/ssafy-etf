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

/** 투자 스타일 유형 코드로 캐릭터 이미지를 반환한다. 결과 없음(null)이나 알 수 없는 코드는 peek 이미지. */
export function getCharacterImage(characterType: string | null): string {
  if (characterType === null) return peekLine
  return CHARACTER_IMAGES[characterType] ?? peekLine
}
