// 홈 캐러셀 메인 카드의 움직이는 그림 (시안 'ETF 탐색 홈 · 미니멀'에서 옮김).
// 카드마다 등장 연출이 다르고, 커서를 올리면 그림이 반응한다
import {
  CX,
  CY,
  LIGHT,
  PH,
  PW,
  TAU,
  WHITE,
  bounce,
  cl,
  css,
  eo,
  eob,
  hex,
  mix,
  pr,
  rng,
  rr,
  type Rgb,
  type Scene,
} from './sceneKit'

/** 국내 대표지수: 면으로 된 블록이 떨어져 칸에 끼워지고, 광택이 쓸고 지나간다. 커서 근처 블록이 들린다 */
export function blocksScene(): Scene {
  const r = rng(29)
  const u = 28
  const cols = 12
  const rows = 9
  const occ = [...Array(rows)].map(() => Array<number>(cols).fill(0))
  type Block = {
    x: number
    y: number
    w: number
    c: Rgb
    ph: number
    hl: boolean
    col: number
    row: number
  }
  const blocks: Block[] = []
  const place = (sz: number, tries: number, pal: string[]) => {
    for (let t = 0; t < tries; t++) {
      const c = Math.floor(r() * (cols - sz + 1))
      const w = Math.floor(r() * (rows - sz + 1))
      let ok = true
      for (let a = 0; a < sz && ok; a++)
        for (let b = 0; b < sz; b++) if (occ[w + a]![c + b]) ok = false
      if (!ok) continue
      for (let a = 0; a < sz; a++) for (let b = 0; b < sz; b++) occ[w + a]![c + b] = 1
      blocks.push({
        x: c * u + (sz * u) / 2,
        y: w * u + (sz * u) / 2,
        w: sz * u - 4,
        c: hex(pal[Math.floor(r() * pal.length)]!),
        ph: r() * TAU,
        hl: sz < 3 && r() < 0.35,
        col: c,
        row: w + sz,
      })
      return
    }
  }
  for (let i = 0; i < 3; i++) place(3, 80, ['#2c6aa6', '#245f99', '#3876b3'])
  for (let i = 0; i < 7; i++) place(2, 80, ['#3f7fbd', '#5590cb', '#2f6eaa', '#6aa2d8'])
  for (let i = 0; i < 26; i++) place(1, 60, ['#5d97d0', '#7fb0e2', '#3a78b6', '#a9cdf2', '#eaf4ff'])
  blocks.sort((a, b) => b.row - a.row || a.col - b.col)

  return {
    draw(ctx, t, te, L, still) {
      const amp = still ? 0 : pr(te, 1.1, 0.8)
      const band = (((t * 0.22) % 1.7) - 0.35) * (PW + PH * 0.6)
      for (const b of blocks) {
        const p = still ? 1 : pr(te, (9 - b.row) * 0.07 + b.col * 0.018, 0.6)
        if (p <= 0) continue
        let x = b.x
        let y = b.y - (1 - bounce(p)) * 170
        let w = b.w
        let c = b.c
        let lift = 0
        if (amp) {
          const g = Math.exp(-((b.x + b.y * 0.6 - band) ** 2) / 2600) * amp
          c = mix(c, LIGHT, g * 0.4)
          if (b.hl)
            c = mix(c, LIGHT, Math.pow(Math.max(0, Math.sin(t * 0.8 + b.ph)), 10) * 0.9 * amp)
          const d = Math.hypot(b.x - L.x, b.y - L.y)
          const f = L.on * cl(1 - d / (70 + b.w * 0.6))
          lift = f
          w *= 1 + f * 0.07
          x += (L.x - CX) * -0.015 * (b.w / 28) * L.on
          y += (L.y - CY) * -0.015 * (b.w / 28) * L.on - f * 5
          c = mix(c, LIGHT, f * 0.35)
        }
        if (lift > 0.02) {
          ctx.fillStyle = css([0, 20, 45], 0.35 * lift)
          rr(ctx, x - w / 2 + 2, y - w / 2 + 6 * lift, w, w, 4)
          ctx.fill()
        }
        const gr = ctx.createLinearGradient(0, y - w / 2, 0, y + w / 2)
        gr.addColorStop(0, css(mix(c, WHITE, 0.12)))
        gr.addColorStop(1, css(mix(c, [2, 30, 60], 0.12)))
        ctx.fillStyle = gr
        rr(ctx, x - w / 2, y - w / 2, w, w, w > 40 ? 5 : 3)
        ctx.fill()
        ctx.fillStyle = css(WHITE, 0.16)
        ctx.fillRect(x - w / 2 + 3, y - w / 2, w - 6, 1.2)
      }
    },
  }
}

/** 미국 대표지수: 500개 종목을 뜻하는 도트 500개가 대각선으로 켜지고, 물결과 밝은 띠가 흐른다. 커서가 렌즈처럼 도트를 밀어낸다 */
export function dotsScene(): Scene {
  const r = rng(11)
  const cols = 25
  const rows = 20
  const sx = (PW - 5) / (cols - 1)
  const sy = (PH - 5) / (rows - 1)
  const bright = new Set([
    '1,1',
    '2,1',
    '16,2',
    '16,3',
    '17,3',
    '6,5',
    '7,5',
    '19,7',
    '19,8',
    '11,7',
    '3,9',
    '3,10',
    '4,10',
    '14,11',
    '15,11',
    '8,12',
    '1,14',
    '9,14',
    '10,14',
    '18,13',
    '12,3',
  ])
  const mid = new Set<string>()
  bright.forEach((k) => {
    const [i, j] = k.split(',').map(Number) as [number, number]
    for (const [a, b] of [
      [1, 0],
      [-1, 0],
      [0, 1],
      [0, -1],
    ] as const) {
      const n = `${i + a},${j + b}`
      if (!bright.has(n) && r() < 0.45) mid.add(n)
    }
  })
  type Dot = {
    x: number
    y: number
    i: number
    j: number
    hi: number
    ph: number
    c: Rgb
    a: number
  }
  const dots: Dot[] = []
  for (let j = 0; j < rows; j++)
    for (let i = 0; i < cols; i++) {
      const k = `${i},${j}`
      const hi = bright.has(k) ? 2 : mid.has(k) ? 1 : 0
      dots.push({
        x: i * sx + 2.5,
        y: j * sy + 2.5,
        i,
        j,
        hi,
        ph: r() * TAU,
        c: hex(hi === 2 ? '#f4f9ff' : hi === 1 ? '#8fbaea' : '#4a86c2'),
        a: hi === 2 ? 1 : hi === 1 ? 0.85 : 0.5 + r() * 0.42,
      })
    }

  return {
    draw(ctx, t, te, L, still) {
      const amp = still ? 0 : pr(te, 0.9, 0.8)
      for (const p of dots) {
        const d0 = (p.i + p.j) * 0.024
        const ap = still ? 1 : pr(te, d0, 0.4)
        if (ap <= 0) continue
        let x = p.x
        let y = p.y
        let s = 4 * eob(ap)
        let c = p.c
        let a = p.a
        if (!still) {
          const fl = 1 - pr(te, d0 + 0.08, 0.45)
          c = mix(c, WHITE, fl * 0.85)
          a = Math.max(a, fl)
        }
        if (amp) {
          y += amp * 2.8 * Math.sin(p.i * 0.42 + p.j * 0.2 - t * 1.7)
          x += amp * 1.1 * Math.cos(p.j * 0.4 - t * 1.2)
          const u = p.i + p.j * 0.55 - (((t * 5.2) % 46) - 12)
          const g = Math.exp((-u * u) / 5) * amp
          c = mix(c, LIGHT, g * 0.75)
          a = Math.min(1, a + g * 0.45)
          s *= 1 + g * 0.3
          if (p.hi === 2) a *= 0.55 + 0.45 * (0.5 + 0.5 * Math.sin(t * 2.4 + p.ph))
          const lx = x - L.x
          const ly = y - L.y
          const ld = Math.hypot(lx, ly) || 1
          if (L.on && ld < 78) {
            const f = (1 - ld / 78) * L.on
            x += (lx / ld) * f * f * 12
            y += (ly / ld) * f * f * 12
            s *= 1 + f * 0.9
            c = mix(c, WHITE, f * 0.85)
            a = Math.max(a, f)
          }
        }
        ctx.fillStyle = css(c, a)
        ctx.fillRect(x - s / 2, y - s / 2, s, s)
      }
    },
  }
}

/** 국내 채권: 만기가 다른 줄마다 이자 칸이 하나씩 켜지고, 만기에 원금 블록이 빛난다. 커서가 올라간 줄은 커지고 빨라진다 */
export function barsScene(): Scene {
  const rowsDef = [3, 4, 5, 7, 8, 10].map((n, i) => ({ n, i, y: 30 + i * 39, clk: -i * 0.45 }))
  return {
    draw(ctx, _t, te, L, still, dt) {
      const amp = still ? 0 : pr(te, 1, 0.5)
      const pw = 22
      const gap = 6
      const x0 = 12
      const ph = 12
      for (const row of rowsDef) {
        const near = L.on * Math.exp(-((L.y - row.y) ** 2) / 260)
        const sp = 1.25 * (1 + near * 1.6)
        if (amp) row.clk += dt * sp
        const cyc = row.n + 2.6
        const tick = still ? row.n * 0.55 : ((row.clk % cyc) + cyc) % cyc
        const hs = 1 + near * 0.35
        for (let k = 0; k < row.n; k++) {
          const p = still ? 1 : eob(pr(te, row.i * 0.08 + k * 0.035, 0.35))
          if (p <= 0) continue
          const x = x0 + k * (pw + gap)
          const age = tick - k
          const lit = amp
            ? age >= 0 && tick < row.n + 0.8
              ? Math.max(0.35, Math.exp(-age * 0.55))
              : 0
            : still && k < tick
              ? 0.6
              : 0
          const w = pw * p
          const h = ph * hs * p
          const c = mix(hex('#2c66a0'), hex('#d6eaff'), lit)
          const glow = lit > 0.6 && amp
          if (glow) {
            ctx.save()
            ctx.shadowColor = '#9fd0ff'
            ctx.shadowBlur = 12 * lit
          }
          ctx.fillStyle = css(c)
          rr(ctx, x + (pw - w) / 2, row.y - h / 2, w, h, h / 2)
          ctx.fill()
          if (glow) ctx.restore()
        }
        const bx = x0 + row.n * (pw + gap) + 4
        const bp = still ? 1 : eob(pr(te, row.i * 0.08 + row.n * 0.035 + 0.1, 0.4))
        if (bp <= 0) continue
        const hit = amp && tick >= row.n && tick < row.n + 1.6 ? 1 - (tick - row.n) / 1.6 : 0
        const s = (18 + hit * 6) * bp
        if (hit > 0) {
          ctx.strokeStyle = css(LIGHT, hit * 0.8)
          ctx.lineWidth = 1.5
          ctx.beginPath()
          ctx.arc(bx + 9, row.y, 10 + (1 - hit) * 22, 0, TAU)
          ctx.stroke()
        }
        ctx.fillStyle = css(mix(hex('#123f6c'), hex('#eef6ff'), hit))
        ctx.strokeStyle = css(mix(hex('#8fbaea'), WHITE, hit))
        ctx.lineWidth = 2
        rr(ctx, bx + 9 - s / 2, row.y - s / 2, s, s, 4)
        ctx.fill()
        ctx.stroke()
      }
    },
  }
}

type Path = { p: [number, number][]; len: number; ph: number; n: number; hi: boolean }
function along(path: Path, u: number): [number, number] {
  let rest = path.len * u
  for (let i = 1; i < path.p.length; i++) {
    const a = path.p[i - 1]!
    const b = path.p[i]!
    const d = Math.hypot(b[0] - a[0], b[1] - a[1])
    if (rest <= d) {
      const f = d ? rest / d : 0
      return [a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f]
    }
    rest -= d
  }
  return path.p[path.p.length - 1]!
}
function partial(ctx: CanvasRenderingContext2D, path: Path, u0: number, u1: number) {
  const n = 24
  ctx.beginPath()
  for (let i = 0; i <= n; i++) {
    const [x, y] = along(path, u0 + ((u1 - u0) * i) / n)
    if (i) ctx.lineTo(x, y)
    else ctx.moveTo(x, y)
  }
  ctx.stroke()
}

/** 반도체: 칩이 튀어나온 뒤 회로선이 그어지고 신호가 빛줄기로 흐른다. 커서를 올리면 신호가 빨라진다 */
export function chipScene(): Scene {
  const r = rng(3)
  const d = 104
  const ps: [number, number][][] = []
  for (let k = 0; k < 6; k++) {
    const p = CX - d / 2 + 12 + k * 16
    const q = CY - d / 2 + 12 + k * 16
    const s = k < 3 ? -1 : 1
    const y1 = CY - d / 2 - 30 - (k % 3) * 14
    const y2 = CY + d / 2 + 30 + ((k + 1) % 3) * 14
    ps.push(
      [
        [p, CY - d / 2],
        [p, y1],
        [p + s * (18 + k * 4), y1],
      ],
      [
        [p, CY + d / 2],
        [p, y2],
        [p + s * (18 + k * 4), y2],
      ],
      [
        [CX - d / 2, q],
        [CX - d / 2 - 34 - (k % 2) * 18, q],
      ],
      [
        [CX + d / 2, q],
        [CX + d / 2 + 34 + ((k + 1) % 2) * 18, q],
      ],
    )
  }
  const paths: Path[] = ps.map((p, n) => {
    let len = 0
    for (let i = 1; i < p.length; i++)
      len += Math.hypot(p[i]![0] - p[i - 1]![0], p[i]![1] - p[i - 1]![1])
    return { p, len, ph: r(), n, hi: n % 5 === 1 }
  })
  const cells: { a: number; b: number; on: boolean; ph: number }[] = []
  for (let a = 0; a < 4; a++)
    for (let b = 0; b < 4; b++) cells.push({ a, b, on: (a * 7 + b * 3) % 5 === 0, ph: r() * TAU })
  let clk = 0

  return {
    draw(ctx, t, te, L, still, dt) {
      const amp = still ? 0 : pr(te, 1.3, 0.6)
      clk += dt * (1 + L.on * 1.8)
      ctx.lineCap = 'round'
      ctx.lineJoin = 'round'
      for (const pa of paths) {
        const p = still ? 1 : eo(pr(te, 0.35 + pa.n * 0.018, 0.55))
        if (p <= 0) continue
        ctx.strokeStyle = css(mix(hex('#4f8ac5'), WHITE, L.on * 0.25))
        ctx.lineWidth = 2
        partial(ctx, pa, 0, p)
        const pp = still ? 1 : pr(te, 0.35 + pa.n * 0.018 + 0.5, 0.25)
        if (pp > 0) {
          const e = pa.p[pa.p.length - 1]!
          const s = 7 * eob(pp)
          ctx.fillStyle = pa.hi ? '#eef6ff' : '#7fb0e2'
          ctx.fillRect(e[0] - s / 2, e[1] - s / 2, s, s)
        }
        if (amp) {
          const u = (clk * 0.45 + pa.ph) % 1.35
          if (u <= 1.15) {
            const u1 = Math.min(1, u)
            const u0 = Math.max(0, u - 0.22)
            if (u1 > u0) {
              ctx.save()
              ctx.shadowColor = '#9fd0ff'
              ctx.shadowBlur = 8
              const [ax, ay] = along(pa, u0)
              const [bx, by] = along(pa, u1)
              const g = ctx.createLinearGradient(ax, ay, bx, by)
              g.addColorStop(0, css(WHITE, 0))
              g.addColorStop(1, css(WHITE, amp))
              ctx.strokeStyle = g
              ctx.lineWidth = 2.6
              partial(ctx, pa, u0, u1)
              ctx.restore()
            }
          }
        }
      }
      const ds = still ? 1 : eob(pr(te, 0, 0.5))
      if (ds <= 0) return
      ctx.save()
      ctx.translate(CX, CY)
      ctx.scale(ds, ds)
      if (amp) {
        ctx.shadowColor = 'rgba(120,180,255,.5)'
        ctx.shadowBlur = 18 + 10 * Math.sin(t * 2) + L.on * 14
      }
      const g = ctx.createLinearGradient(0, -d / 2, 0, d / 2)
      g.addColorStop(0, '#155892')
      g.addColorStop(1, '#0b3d6a')
      ctx.fillStyle = g
      rr(ctx, -d / 2, -d / 2, d, d, 7)
      ctx.fill()
      ctx.shadowBlur = 0
      ctx.strokeStyle = '#8fbaea'
      ctx.lineWidth = 2
      ctx.stroke()
      for (const c of cells) {
        const cp = still ? 1 : eob(pr(te, 0.2 + (c.a + c.b) * 0.04, 0.3))
        if (cp <= 0) continue
        let col = hex('#3e7bb8')
        if (c.on) col = mix(col, WHITE, amp ? 0.55 + 0.45 * Math.sin(t * 2.2 + c.ph) : 0.9)
        else if (amp)
          col = mix(col, LIGHT, Math.pow(Math.max(0, Math.sin(t * 1.3 + c.ph)), 12) * 0.8)
        const s = 13 * cp
        ctx.fillStyle = css(col)
        rr(ctx, -27 + c.a * 18 - s / 2, -27 + c.b * 18 - s / 2, s, s, 2)
        ctx.fill()
      }
      ctx.restore()
    },
  }
}

/** 분배: 파이가 그려진 뒤 조각이 떨어져 주변 원으로 날아가고, 빈자리는 다시 차오른다. 커서 쪽 원으로 조각이 날아간다 */
export function pieScene(): Scene {
  const rc = [...Array(6)].map((_, j) => {
    const a = -Math.PI / 2 + (j * TAU) / 6 + TAU / 12
    return { x: CX + Math.cos(a) * 138, y: CY + Math.sin(a) * 98, f: 0.4, hit: 0 }
  })
  let clk = 0
  let ev = -1
  let tg = 0
  let arrived = false
  const sector = (
    ctx: CanvasRenderingContext2D,
    a0: number,
    a1: number,
    r0: number,
    r1: number,
  ) => {
    ctx.beginPath()
    ctx.arc(0, 0, r1, a0, a1)
    ctx.arc(0, 0, r0, a1, a0, true)
    ctx.closePath()
  }

  return {
    draw(ctx, t, te, L, still, dt) {
      const N = 8
      const span = TAU / N
      const gap = 0.035
      const R0 = 24
      const R1 = 64
      const amp = still ? 0 : pr(te, 1.2, 0.3)
      const pal = ['#2f6eaa', '#4b88c6', '#3a78b6', '#6aa2d8']
      const near =
        L.on > 0.05
          ? rc.reduce(
              (best, r, j) =>
                Math.hypot(r.x - L.x, r.y - L.y) < Math.hypot(rc[best]!.x - L.x, rc[best]!.y - L.y)
                  ? j
                  : best,
              0,
            )
          : -1
      clk += dt * amp * (1 + L.on * 0.6)
      const P = 1.35
      const e = Math.floor(clk / P)
      const u = amp ? (clk % P) / P : 1
      if (e !== ev) {
        ev = e
        tg = near >= 0 ? near : e % 6
        arrived = false
      }
      const rot = still ? -Math.PI / 2 : -Math.PI / 2 + t * 0.12
      const w = ((e % N) + N) % N
      ctx.strokeStyle = css(hex('#4a86c2'), 0.22)
      ctx.lineWidth = 1
      ctx.beginPath()
      ctx.ellipse(CX, CY, 138, 98, 0, 0, TAU)
      ctx.stroke()
      rc.forEach((r, j) => {
        r.f = Math.max(0.3, r.f - dt * 0.1)
        r.hit = Math.max(0, r.hit - dt * 1.6)
        const p = still ? 1 : eob(pr(te, 0.55 + j * 0.06, 0.35))
        if (p <= 0) return
        const hv = j === near ? L.on : 0
        const rad = (12 + hv * 3 + r.hit * 3) * p
        if (r.hit > 0) {
          ctx.strokeStyle = css(LIGHT, r.hit * 0.8)
          ctx.lineWidth = 1.5
          ctx.beginPath()
          ctx.arc(r.x, r.y, rad + (1 - r.hit) * 18, 0, TAU)
          ctx.stroke()
        }
        ctx.fillStyle = '#0b3d6a'
        ctx.beginPath()
        ctx.arc(r.x, r.y, rad, 0, TAU)
        ctx.fill()
        const fr = rad * (still ? 0.55 : r.f)
        const g = ctx.createRadialGradient(
          r.x - fr * 0.3,
          r.y - fr * 0.3,
          0,
          r.x,
          r.y,
          Math.max(0.1, fr),
        )
        g.addColorStop(0, '#ffffff')
        g.addColorStop(1, '#9cc6f2')
        ctx.fillStyle = g
        ctx.beginPath()
        ctx.arc(r.x, r.y, fr, 0, TAU)
        ctx.fill()
        ctx.strokeStyle = css(mix(hex('#8fbaea'), WHITE, hv + r.hit))
        ctx.lineWidth = 1.6
        ctx.beginPath()
        ctx.arc(r.x, r.y, rad, 0, TAU)
        ctx.stroke()
      })
      const gl = ctx.createRadialGradient(CX, CY, R0, CX, CY, R1 + 26)
      gl.addColorStop(0, 'rgba(120,180,255,.22)')
      gl.addColorStop(1, 'rgba(120,180,255,0)')
      ctx.fillStyle = gl
      ctx.beginPath()
      ctx.arc(CX, CY, R1 + 26, 0, TAU)
      ctx.fill()
      ctx.save()
      ctx.translate(CX, CY)
      for (let i = 0; i < N; i++) {
        const p = still ? 1 : eo(pr(te, i * 0.07, 0.35))
        if (p <= 0) continue
        const a0 = rot + i * span + gap
        const a1 = a0 + (span - 2 * gap) * p
        let r1 = R1
        let col = hex(pal[i % 4]!)
        if (amp && i === w) {
          if (u < 0.3) continue
          const q = eo(cl((u - 0.3) / 0.7))
          r1 = R0 + (R1 - R0) * q
          col = mix(col, LIGHT, (1 - q) * 0.8)
        }
        const g = ctx.createRadialGradient(0, 0, R0, 0, 0, r1)
        g.addColorStop(0, css(mix(col, [2, 30, 60], 0.15)))
        g.addColorStop(1, css(mix(col, WHITE, 0.18)))
        ctx.fillStyle = g
        sector(ctx, a0, a1, R0, r1)
        ctx.fill()
      }
      const cp = still ? 1 : eob(pr(te, 0, 0.4))
      const pulse = amp ? 1 + 0.12 * Math.sin(t * 3) : 1
      ctx.fillStyle = '#eaf4ff'
      ctx.beginPath()
      ctx.arc(0, 0, 9 * cp * pulse, 0, TAU)
      ctx.fill()
      ctx.restore()
      if (amp && u < 0.82) {
        const am = rot + w * span + span / 2
        const r = rc[tg]!
        const out = u < 0.18 ? eo(u / 0.18) * 12 : 12
        const mx = CX + Math.cos(am) * (44 + out)
        const my = CY + Math.sin(am) * (44 + out)
        let x = mx
        let y = my
        let sc = 1
        let sp = 0
        if (u >= 0.18) {
          const q = cl((u - 0.18) / 0.6)
          const e2 = q < 0.5 ? 2 * q * q : 1 - (-2 * q + 2) ** 2 / 2
          const cx2 = (mx + r.x) / 2 + Math.cos(am) * 40
          const cy2 = (my + r.y) / 2 + Math.sin(am) * 40
          const k = 1 - e2
          x = k * k * mx + 2 * k * e2 * cx2 + e2 * e2 * r.x
          y = k * k * my + 2 * k * e2 * cy2 + e2 * e2 * r.y
          sc = 1 - 0.65 * e2
          sp = e2 * 2.4
        }
        ctx.save()
        ctx.translate(x, y)
        ctx.rotate(sp)
        ctx.scale(sc, sc)
        ctx.translate(-Math.cos(am) * 44, -Math.sin(am) * 44)
        ctx.shadowColor = 'rgba(170,210,255,.9)'
        ctx.shadowBlur = 14
        ctx.fillStyle = '#d6eaff'
        sector(ctx, am - span / 2 + gap, am + span / 2 - gap, R0, R1)
        ctx.fill()
        ctx.restore()
      }
      if (amp && u >= 0.78 && !arrived) {
        arrived = true
        const r = rc[tg]!
        r.f = Math.min(1, r.f + 0.45)
        r.hit = 1
      }
    },
  }
}
