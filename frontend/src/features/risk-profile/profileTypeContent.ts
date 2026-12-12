import dmg from '@/assets/characters/d-m-g.webp'
import dmi from '@/assets/characters/d-m-i.webp'
import dtg from '@/assets/characters/d-t-g.webp'
import dti from '@/assets/characters/d-t-i.webp'
import smg from '@/assets/characters/s-m-g.webp'
import smi from '@/assets/characters/s-m-i.webp'
import stg from '@/assets/characters/s-t-g.webp'
import sti from '@/assets/characters/s-t-i.webp'

// 유형 이름·한마디·설명·이미지 (테스트 콘텐츠 3절). 문구가 '미정'이면 null로 두고, 화면은 그 줄을 숨긴다.
// 설명의 마지막 문장은 세 축 판정값에서 나온 ETF 성격이다(3절). 한마디는 공유 미리보기(OG) 설명에도 쓴다(BE profile-types.json)
// number는 3절 표 순서(01~08)로, 결과 그림 라벨에 쓴다. tape는 목업의 라벨 색이다
export type ProfileTypeContent = {
  name: string
  tagline: string | null
  description: string | null
  number: string
  image: string
  tape: 'violet' | 'lime'
}

type Entry = Omit<ProfileTypeContent, 'number'> & { code: string }
const ENTRIES: Entry[] = [
  {
    code: 'S-M-I',
    name: '차곡차곡 수집가',
    tagline: '조금씩, 고르게, 꼬박꼬박 모아요',
    description:
      '가격이 크게 흔들리면 마음이 쓰여서, 한곳보다 여러 곳에 나눠 담는 게 편해요. 수익은 적더라도 자주 받는 쪽이 좋아요. 대표지수 ETF 가운데 출렁임이 작은 쪽을 먼저 보고, 분배금을 달마다 또는 석 달마다 나눠 주는 ETF를 살펴봐요.',
    image: smi,
    tape: 'violet',
  },
  {
    code: 'S-M-G',
    name: '느린 완성가',
    tagline: '서두르지 않고 넓게 담아 키워요',
    description:
      '큰 출렁임은 부담스럽지만, 여러 곳에 나눠 담고 오래 기다리는 건 자신 있어요. 받은 수익은 꺼내 쓰기보다 다시 굴리고 싶어요. 대표지수 ETF 가운데 출렁임이 작은 쪽을 먼저 보고, 분배금이 없거나, 분배금을 다시 투자하거나 드물게 나눠 주는 ETF를 살펴봐요.',
    image: smg,
    tape: 'lime',
  },
  {
    code: 'S-T-I',
    name: '꼼꼼한 단골',
    tagline: '잘 아는 분야에서 조심스럽게 받아요',
    description:
      '관심 가는 분야가 있지만, 가격이 크게 흔들리는 건 조심스러워요. 수익은 조금씩이라도 꼬박꼬박 받는 게 좋아요. 한 분야에 모아 담는 테마 ETF 가운데 출렁임이 작은 쪽을 먼저 보고, 분배금을 달마다 또는 석 달마다 나눠 주는 ETF를 살펴봐요.',
    image: sti,
    tape: 'violet',
  },
  {
    code: 'S-T-G',
    name: '한 우물 연구가',
    tagline: '한 분야를 깊게, 차분히 기다려요',
    description:
      '한 분야를 꾸준히 지켜보는 편이고, 큰 출렁임은 피하고 싶어요. 수익은 당장 받기보다 쌓아서 키우고 싶어요. 한 분야에 모아 담는 테마 ETF 가운데 출렁임이 작은 쪽을 먼저 보고, 분배금이 없거나, 분배금을 다시 투자하거나 드물게 나눠 주는 ETF를 살펴봐요.',
    image: stg,
    tape: 'lime',
  },
  {
    code: 'D-M-I',
    name: '여유로운 수집가',
    tagline: '출렁여도 느긋하게, 넓게 담고 자주 받아요',
    description:
      '가격이 오르내려도 크게 흔들리지 않고, 여러 곳에 고르게 나눠 담는 쪽이에요. 수익은 꼬박꼬박 받아 쓰는 재미가 좋아요. 대표지수 ETF를 출렁임만으로 가리지 않고 넓게 보면서, 분배금을 달마다 또는 석 달마다 나눠 주는 ETF를 살펴봐요.',
    image: dmi,
    tape: 'lime',
  },
  {
    code: 'D-M-G',
    name: '오래가는 여행자',
    tagline: '멀리 보고 넓게 담아 오래 굴려요',
    description:
      '중간에 출렁여도 길게 보고 기다릴 수 있고, 한곳보다 여러 곳에 나눠 담는 게 편해요. 받은 수익은 다시 굴려서 나중에 크게 받고 싶어요. 대표지수 ETF를 출렁임만으로 가리지 않고 넓게 보면서, 분배금이 없거나, 분배금을 다시 투자하거나 드물게 나눠 주는 ETF를 살펴봐요.',
    image: dmg,
    tape: 'violet',
  },
  {
    code: 'D-T-I',
    name: '취향 있는 단골',
    tagline: '좋아하는 분야에 담고 꼬박꼬박 받아요',
    description:
      '끌리는 분야가 분명하고, 가격이 오르내려도 느긋한 편이에요. 수익은 조금씩이라도 자주 받는 게 좋아요. 한 분야에 모아 담는 테마 ETF를 출렁임만으로 가리지 않고 넓게 보면서, 분배금을 달마다 또는 석 달마다 나눠 주는 ETF를 살펴봐요.',
    image: dti,
    tape: 'lime',
  },
  {
    code: 'D-T-G',
    name: '느긋한 탐험가',
    tagline: '끌리는 분야에 담아 크게 키워요',
    description:
      '관심 가는 분야에 집중하고, 출렁임이 있어도 길게 기다릴 수 있어요. 수익은 당장보다 나중에 크게 받는 쪽이 좋아요. 한 분야에 모아 담는 테마 ETF를 출렁임만으로 가리지 않고 넓게 보면서, 분배금이 없거나, 분배금을 다시 투자하거나 드물게 나눠 주는 ETF를 살펴봐요.',
    image: dtg,
    tape: 'violet',
  },
]

const PROFILE_TYPES = new Map<string, ProfileTypeContent>(
  ENTRIES.map(({ code, ...content }, i) => [
    code,
    { ...content, number: String(i + 1).padStart(2, '0') },
  ]),
)

/** 유형 코드(`profileType`, 예: `S-M-I`)로 콘텐츠를 찾는다. 모르는 코드면 null */
export function findProfileTypeContent(profileType: string): ProfileTypeContent | null {
  return PROFILE_TYPES.get(profileType) ?? null
}

// 결과 화면 맨 아래 고지 (테스트 콘텐츠 3-1절, 목업 문구). 적합성·등급 표현을 쓰지 않는다(ADR 0019)
export const RESULT_DISCLAIMER =
  '답변을 바탕으로 한 참고 결과예요. 실제 투자는 상품 정보를 직접 확인한 뒤 결정해주세요.'

// 태그를 목업처럼 해시태그로 보여 준다. 서버가 주는 표시 이름(투자 기간·관심 분야)에서 만든다
const PERIOD_TAGS: Record<string, string> = {
  '1년 안': '#1년_안에_쓸_돈',
  '1~3년': '#1~3년_투자',
  '3년+': '#3년_이상_투자',
}
const hashtag = (text: string) => `#${text.trim().replace(/[\s·]+/g, '_')}`

export function periodTag(investmentPeriod: string): string {
  return PERIOD_TAGS[investmentPeriod] ?? hashtag(investmentPeriod)
}

export function topicTag(interestTopic: string): string {
  return interestTopic === '상관없음' ? '#관심_분야_상관없음' : `${hashtag(interestTopic)}_관심`
}
