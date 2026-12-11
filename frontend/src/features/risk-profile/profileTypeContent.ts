import dmg from '@/assets/characters/d-m-g.webp'
import dmi from '@/assets/characters/d-m-i.webp'
import dtg from '@/assets/characters/d-t-g.webp'
import dti from '@/assets/characters/d-t-i.webp'
import smg from '@/assets/characters/s-m-g.webp'
import smi from '@/assets/characters/s-m-i.webp'
import stg from '@/assets/characters/s-t-g.webp'
import sti from '@/assets/characters/s-t-i.webp'

// 유형 이름·한마디·설명·이미지 (테스트 콘텐츠 3절). 문구가 '미정'이면 null로 두고, 화면은 그 줄을 숨긴다.
// number는 3절 표 순서(01~08)로, 결과 그림 라벨에 쓴다. tape는 목업의 라벨 색이다
export type ProfileTypeContent = {
  name: string
  tagline: string | null
  description: string | null
  number: string
  image: string
  tape: 'violet' | 'lime'
}

type Entry = [code: string, name: string, image: string, tape: ProfileTypeContent['tape']]
const ENTRIES: Entry[] = [
  ['S-M-I', '차곡차곡 수집가', smi, 'violet'],
  ['S-M-G', '느린 완성가', smg, 'lime'],
  ['S-T-I', '꼼꼼한 단골', sti, 'violet'],
  ['S-T-G', '한 우물 연구가', stg, 'lime'],
  ['D-M-I', '여유로운 수집가', dmi, 'lime'],
  ['D-M-G', '오래가는 여행자', dmg, 'violet'],
  ['D-T-I', '취향 있는 단골', dti, 'lime'],
  ['D-T-G', '느긋한 탐험가', dtg, 'violet'],
]

const PROFILE_TYPES = new Map<string, ProfileTypeContent>(
  ENTRIES.map(([code, name, image, tape], i) => [
    code,
    { name, tagline: null, description: null, number: String(i + 1).padStart(2, '0'), image, tape },
  ]),
)

/** 유형 코드(`profileType`, 예: `S-M-I`)로 콘텐츠를 찾는다. 모르는 코드면 null */
export function findProfileTypeContent(profileType: string): ProfileTypeContent | null {
  return PROFILE_TYPES.get(profileType) ?? null
}

// 결과 화면 맨 아래 고지 (테스트 콘텐츠 3-1절). 적합성·등급 표현을 쓰지 않는다(ADR 0019)
export const RESULT_DISCLAIMER =
  '답을 바탕으로 나눈 투자 스타일이에요. 투자 권유가 아니니 최종 판단은 직접 해 주세요.'
