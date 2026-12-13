// 사용자가 쓴 글(게시글 제목·본문, 댓글)의 공통 정리와 길이 (MVP-C03·C04·C07·C08 공통 규칙).
// BE global/text/UserText와 같은 순서·같은 문자 집합으로 처리한다.
// JS trim()은 U+0085(NEL)를 남기고 U+FEFF(BOM)를 지워 Unicode White_Space와 달라 쓰지 않는다.
// White_Space 문자는 모두 BMP라 UTF-16 한 칸씩 보면 된다. 정규식 `\p{White_Space}+$`는 가운데 공백이 많으면
// 공백마다 다시 훑어 느려지므로, 양 끝에서 한 번씩만 안쪽으로 옮긴다
const WHITE_SPACE = /^\p{White_Space}$/u
const isWhiteSpace = (char: string) => WHITE_SPACE.test(char)

/** CRLF·CR을 LF로 바꾸고 양 끝의 White_Space를 지운다. 가운데 공백과 줄바꿈은 둔다 */
export function normalizeUserText(value: string): string {
  const text = value.replace(/\r\n?/g, '\n')
  let start = 0
  let end = text.length
  while (start < end && isWhiteSpace(text[start]!)) start++
  while (end > start && isWhiteSpace(text[end - 1]!)) end--
  return text.slice(start, end)
}

/** 코드 포인트 수. 서버와 DB가 같은 단위로 센다 */
export function userTextLength(value: string): number {
  return [...value].length
}
