export type CompareMarkInput = {
  netAssets: number | null
  totalFee: number | null
  delisted: boolean
}

type Pair = [string | null, string | null]

export type CompareMarks = {
  /** 순자산총액이 큰 쪽의 '더 큼' */
  netAssets: Pair
  /** 총보수가 낮은 쪽의 '더 낮음' */
  totalFee: Pair
}

const NONE: Pair = [null, null]

/** 두 값이 모두 있고 다를 때만 leftWins가 고른 쪽에 글자를 붙인다 */
function mark(
  a: number | null,
  b: number | null,
  text: string,
  leftWins: (a: number, b: number) => boolean,
): Pair {
  if (a === null || b === null || a === b) return [...NONE]
  return leftWins(a, b) ? [text, null] : [null, text]
}

/**
 * 비교 화면이 짚어 주는 차이 (CMP-02). 순자산총액이 큰 쪽에 '더 큼', 총보수가 낮은 쪽에 '더 낮음'을 붙인다.
 * 한쪽 값이 없거나 두 값이 같거나, ETF가 하나뿐이거나, 상장폐지 열이 있으면 붙이지 않는다.
 * 순위·권유가 아니라 차이만 글자로 짚는다.
 */
export function compareMarks(
  left: CompareMarkInput | null,
  right: CompareMarkInput | null,
): CompareMarks {
  if (!left || !right || left.delisted || right.delisted) {
    return { netAssets: [...NONE], totalFee: [...NONE] }
  }
  return {
    netAssets: mark(left.netAssets, right.netAssets, '더 큼', (a, b) => a > b),
    totalFee: mark(left.totalFee, right.totalFee, '더 낮음', (a, b) => a < b),
  }
}
