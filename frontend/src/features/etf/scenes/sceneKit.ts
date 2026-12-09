// 홈 캐러셀 카드 그림의 공용 도구 (시안 'ETF 탐색 홈 · 미니멀'에서 옮김). 캔버스 그림이라 색은 디자인 토큰이 아닌 RGB 값으로 쓴다
export type Rgb = [number, number, number]
/** 커서 렌즈: 그림 좌표의 커서 위치와 켜진 정도(0~1) */
export type Lens = { x: number; y: number; on: number }
export type Scene = {
  /** t: 흐른 시간(초), te: 등장 뒤 흐른 시간(초), still: 움직임 줄이기면 멈춘 그림 */
  draw(
    ctx: CanvasRenderingContext2D,
    t: number,
    te: number,
    lens: Lens,
    still: boolean,
    dt: number,
  ): void
}

export const PW = 336
export const PH = 256
export const TAU = Math.PI * 2
export const CX = PW / 2
export const CY = PH / 2

export const hex = (h: string): Rgb => [
  parseInt(h.slice(1, 3), 16),
  parseInt(h.slice(3, 5), 16),
  parseInt(h.slice(5, 7), 16),
]
export const WHITE: Rgb = [240, 247, 255]
export const LIGHT: Rgb = [205, 227, 252]
export const mix = (c: Rgb, t: Rgb, f: number): Rgb => [
  c[0] + (t[0] - c[0]) * f,
  c[1] + (t[1] - c[1]) * f,
  c[2] + (t[2] - c[2]) * f,
]
export const css = (c: Rgb, a = 1) =>
  `rgba(${c[0] | 0},${c[1] | 0},${c[2] | 0},${Math.max(0, Math.min(1, a)).toFixed(3)})`
export const cl = (v: number) => (v < 0 ? 0 : v > 1 ? 1 : v)
/** te가 d초부터 du초 동안 0→1로 가는 진행도 */
export const pr = (te: number, d: number, du: number) => cl((te - d) / du)
export const eo = (x: number) => 1 - (1 - x) ** 3
export const eob = (x: number) => {
  if (x <= 0) return 0
  const c1 = 1.7
  const c3 = c1 + 1
  return Math.max(0, 1 + c3 * (x - 1) ** 3 + c1 * (x - 1) ** 2)
}
export const bounce = (x: number) => {
  const n = 7.5625
  const d = 2.75
  if (x < 1 / d) return n * x * x
  if (x < 2 / d) return n * (x -= 1.5 / d) * x + 0.75
  if (x < 2.5 / d) return n * (x -= 2.25 / d) * x + 0.9375
  return n * (x -= 2.625 / d) * x + 0.984375
}
/** 늘 같은 그림이 나오도록 씨앗값으로 만드는 난수 */
export const rng = (seed: number) => {
  let s = seed
  return () => (s = (s * 16807) % 2147483647) / 2147483647
}
export const rr = (
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
) => {
  ctx.beginPath()
  if (ctx.roundRect) ctx.roundRect(x, y, w, h, r)
  else ctx.rect(x, y, w, h)
}
