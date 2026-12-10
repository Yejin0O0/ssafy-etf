// Unicode White_Space. JS의 \s에는 U+0085(NEL)가 빠져 있어 함께 넣는다
const WHITE_SPACE = /[\s\u0085]/u

/** 한 글자를 서버와 같은 순서로 정규화한다: NFKC → 영문 소문자 → 공백 제거 (MVP-S01 보충) */
function normalizeChar(char: string) {
  return [...char.normalize('NFKC').toLowerCase()].filter((c) => !WHITE_SPACE.test(c)).join('')
}

function normalize(text: string) {
  return [...text].map(normalizeChar).join('')
}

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
  for (const char of text) {
    for (const c of normalizeChar(char)) {
      haystack += c
      for (let i = 0; i < c.length; i++) from.push({ start: offset, end: offset + char.length })
    }
    offset += char.length
  }
  const at = haystack.indexOf(needle)
  if (at < 0) return null
  return { start: from[at]!.start, end: from[at + needle.length - 1]!.end }
}
