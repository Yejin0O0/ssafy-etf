// Unicode White_Space. JS의 \s에는 U+0085(NEL)가 빠져 있어 함께 넣는다
const WHITE_SPACE = /[\s\u0085]/u

/** 서버와 같은 순서로 정규화한다: NFKC → 영문 소문자 → 공백 제거 (MVP-S01 보충) */
function normalize(text: string) {
  return [...text.normalize('NFKC').toLowerCase()].filter((c) => !WHITE_SPACE.test(c)).join('')
}

// 자모 분리형 한글(ㅁ+ㅣ)은 한 글자 묶음으로 정규화해야 '미'가 된다. 화면에 보이는 글자 단위로 나눈다
const graphemes = new Intl.Segmenter(undefined, { granularity: 'grapheme' })

/** 정규화하면 빈 검색어다. 드롭다운을 조회하지 않고 Enter로도 검색하지 않는다 (MVP-S01 보충) */
export function isBlankSearch(query: string) {
  return normalize(query) === ''
}

/**
 * 종목명에서 검색어와 일치하는 구간(원래 글자 기준, end는 포함하지 않음).
 * 서버와 같은 정규화로 비교해 공백·대소문자·전각이 달라도 강조할 수 있게 한다. 없으면 null
 */
export function findSearchMatch(
  text: string,
  query: string,
): { start: number; end: number } | null {
  const needle = normalize(query)
  if (needle === '') return null
  // 정규화한 글자마다 원래 문자열의 어느 구간에서 왔는지 적어 둔다
  let haystack = ''
  const from: { start: number; end: number }[] = []
  let offset = 0
  for (const { segment } of graphemes.segment(text)) {
    const normalized = normalize(segment)
    haystack += normalized
    for (let i = 0; i < normalized.length; i++) {
      from.push({ start: offset, end: offset + segment.length })
    }
    offset += segment.length
  }
  const at = haystack.indexOf(needle)
  if (at < 0) return null
  return { start: from[at]!.start, end: from[at + needle.length - 1]!.end }
}
