// 시안에 없던 홈 INDEX의 카드 그림. 시안 그림과 같은 색·등장 방식(아래에서 튀어 오르며 등장, 커서에 반응)을 따른다
import {
  CX,
  LIGHT,
  PH,
  PW,
  TAU,
  WHITE,
  cl,
  css,
  eo,
  eob,
  hex,
  mix,
  pr,
  rng,
  rr,
  type Scene,
} from './sceneKit'

/** AI·기술: 층층이 이어진 신경망. 신호가 선을 타고 흐르고 닿은 노드가 빛난다. 커서 근처 노드가 신호를 더 자주 쏜다 */
export function networkScene(): Scene {
  const r = rng(7)
  const layers = [4, 6, 6, 3]
  const nodes = layers.flatMap((n, l) =>
    [...Array(n)].map((_, k) => ({
      x: 34 + (l * (PW - 68)) / (layers.length - 1),
      y: PH / 2 + (k - (n - 1) / 2) * 38,
      l,
      glow: 0,
    })),
  )
  const edges: { a: number; b: number; ph: number; sp: number }[] = []
  nodes.forEach((a, i) =>
    nodes.forEach((b, j) => {
      if (b.l === a.l + 1 && r() < 0.72) edges.push({ a: i, b: j, ph: r(), sp: 0.5 + r() * 0.5 })
    }),
  )
  let clk = 0
  return {
    draw(ctx, t, te, L, still, dt) {
      const amp = still ? 0 : pr(te, 1, 0.5)
      clk += dt
      const near = nodes.map((n) => L.on * cl(1 - Math.hypot(n.x - L.x, n.y - L.y) / 60))
      ctx.lineCap = 'round'
      for (const e of edges) {
        const a = nodes[e.a]!
        const b = nodes[e.b]!
        const p = still ? 1 : eo(pr(te, 0.25 + a.l * 0.18, 0.4))
        if (p <= 0) continue
        const hot = Math.max(near[e.a]!, near[e.b]!)
        ctx.strokeStyle = css(mix(hex('#2f6eaa'), LIGHT, hot * 0.6), 0.45 + hot * 0.4)
        ctx.lineWidth = 1.2 + hot
        ctx.beginPath()
        ctx.moveTo(a.x, a.y)
        ctx.lineTo(a.x + (b.x - a.x) * p, a.y + (b.y - a.y) * p)
        ctx.stroke()
        if (!amp) continue
        const u = (clk * e.sp * (1 + near[e.a]! * 2.5) + e.ph) % 1.6
        if (u > 1) continue
        if (u > 0.92) b.glow = 1
        const x = a.x + (b.x - a.x) * u
        const y = a.y + (b.y - a.y) * u
        ctx.save()
        ctx.shadowColor = '#9fd0ff'
        ctx.shadowBlur = 10
        ctx.fillStyle = css(WHITE, amp)
        ctx.beginPath()
        ctx.arc(x, y, 2.4 + near[e.a]! * 1.5, 0, TAU)
        ctx.fill()
        ctx.restore()
      }
      nodes.forEach((n, i) => {
        const p = still ? 1 : eob(pr(te, n.l * 0.18 + (i % 6) * 0.03, 0.35))
        if (p <= 0) return
        n.glow = Math.max(0, n.glow - dt * 1.8)
        const lit = Math.max(n.glow * amp, near[i]!)
        const rad = (9 + lit * 3) * p
        if (lit > 0.05) {
          ctx.fillStyle = css(LIGHT, lit * 0.25)
          ctx.beginPath()
          ctx.arc(n.x, n.y, rad + 8, 0, TAU)
          ctx.fill()
        }
        ctx.fillStyle = css(mix(hex('#123f6c'), hex('#d6eaff'), lit))
        ctx.strokeStyle = css(mix(hex('#8fbaea'), WHITE, lit))
        ctx.lineWidth = 2
        ctx.beginPath()
        ctx.arc(n.x, n.y, rad, 0, TAU)
        ctx.fill()
        ctx.stroke()
      })
    },
  }
}

/** 2차전지: 배터리 셀 세 개가 번갈아 충전되고, 다 차면 번쩍인다. 커서를 올린 셀은 빨리 찬다 */
export function batteryScene(): Scene {
  const cells = [0, 1, 2].map((i) => ({ x: CX + (i - 1) * 96, lv: i * 0.33, flash: 0 }))
  const w = 64
  const h = 150
  const top = PH / 2 - h / 2 + 10
  return {
    draw(ctx, t, te, L, still, dt) {
      const amp = still ? 0 : pr(te, 0.9, 0.5)
      cells.forEach((c, i) => {
        const p = still ? 1 : eob(pr(te, i * 0.12, 0.5))
        if (p <= 0) return
        const hover =
          L.on * (Math.abs(L.x - c.x) < w / 2 + 10 && L.y > top - 20 && L.y < top + h + 10 ? 1 : 0)
        if (amp) {
          c.lv += dt * (0.18 + hover * 0.9) * amp
          if (c.lv >= 1) {
            c.lv = 0
            c.flash = 1
          }
        }
        c.flash = Math.max(0, c.flash - dt * 1.5)
        const lv = still ? 0.35 + i * 0.25 : c.lv
        const y0 = top + (1 - p) * 60
        ctx.globalAlpha = Math.min(1, p * 2)
        ctx.fillStyle = '#8fbaea'
        rr(ctx, c.x - 12, y0 - 12, 24, 12, 3)
        ctx.fill()
        ctx.fillStyle = '#0b3d6a'
        ctx.strokeStyle = css(mix(hex('#8fbaea'), WHITE, c.flash + hover * 0.5))
        ctx.lineWidth = 2.5
        rr(ctx, c.x - w / 2, y0, w, h, 10)
        ctx.fill()
        ctx.stroke()
        const fh = (h - 12) * lv
        const g = ctx.createLinearGradient(0, y0 + h, 0, y0 + h - fh)
        g.addColorStop(0, '#2f6eaa')
        g.addColorStop(1, css(mix(hex('#6aa2d8'), WHITE, c.flash * 0.7 + hover * 0.2)))
        ctx.fillStyle = g
        rr(ctx, c.x - w / 2 + 6, y0 + h - 6 - fh, w - 12, fh, 6)
        ctx.fill()
        for (let k = 1; k < 4; k++) {
          ctx.fillStyle = css(WHITE, 0.12)
          ctx.fillRect(c.x - w / 2 + 6, y0 + 6 + ((h - 12) * k) / 4, w - 12, 1.5)
        }
        if (amp && (hover > 0 || c.flash > 0 || Math.sin(t * 3 + i) > 0.6)) {
          const s = 1 + c.flash * 0.4
          ctx.save()
          ctx.translate(c.x, y0 + h / 2)
          ctx.scale(s, s)
          ctx.shadowColor = '#9fd0ff'
          ctx.shadowBlur = 10
          ctx.fillStyle = css(WHITE, 0.9)
          ctx.beginPath()
          ctx.moveTo(4, -22)
          ctx.lineTo(-10, 3)
          ctx.lineTo(0, 3)
          ctx.lineTo(-4, 22)
          ctx.lineTo(10, -3)
          ctx.lineTo(0, -3)
          ctx.closePath()
          ctx.fill()
          ctx.restore()
        }
        ctx.globalAlpha = 1
      })
    },
  }
}

/** 리츠: 건물들이 솟아오르고 창에 불이 켜진다. 임대료 동전이 건물에서 나와 아래로 모인다. 커서를 올린 건물은 불이 다 켜지고 동전을 더 낸다 */
export function buildingsScene(): Scene {
  const r = rng(19)
  const base = PH - 34
  const bs = [
    { x: 26, w: 52, h: 118 },
    { x: 86, w: 64, h: 176 },
    { x: 158, w: 48, h: 138 },
    { x: 214, w: 70, h: 196 },
    { x: 292, w: 34, h: 96 },
  ].map((b, i) => ({
    ...b,
    i,
    wins: [...Array(Math.floor((b.h - 20) / 22))].flatMap((_, row) =>
      [...Array(Math.max(1, Math.floor((b.w - 12) / 16)))].map((__, col) => ({
        row,
        col,
        ph: r() * TAU,
        on: r() < 0.4,
      })),
    ),
  }))
  const coins: { x: number; y: number; vy: number; life: number }[] = []
  let clk = 0
  return {
    draw(ctx, t, te, L, still, dt) {
      const amp = still ? 0 : pr(te, 1, 0.5)
      clk += dt
      ctx.strokeStyle = css(hex('#4a86c2'), 0.4)
      ctx.lineWidth = 1
      ctx.beginPath()
      ctx.moveTo(14, base + 0.5)
      ctx.lineTo(PW - 14, base + 0.5)
      ctx.stroke()
      for (const b of bs) {
        const p = still ? 1 : eo(pr(te, b.i * 0.1, 0.6))
        if (p <= 0) continue
        const hover = L.on * (L.x > b.x && L.x < b.x + b.w && L.y > base - b.h - 10 ? 1 : 0)
        const h = b.h * p
        const g = ctx.createLinearGradient(0, base - h, 0, base)
        g.addColorStop(0, css(mix(hex('#2f6eaa'), LIGHT, hover * 0.25)))
        g.addColorStop(1, '#174a7c')
        ctx.fillStyle = g
        rr(ctx, b.x, base - h, b.w, h, 3)
        ctx.fill()
        if (p < 1) continue
        for (const w of b.wins) {
          const lit =
            hover > 0
              ? 1
              : still
                ? w.on
                  ? 1
                  : 0
                : w.on
                  ? 0.55 + 0.45 * Math.sin(t * 0.7 + w.ph)
                  : Math.pow(Math.max(0, Math.sin(t * 0.5 + w.ph)), 20)
          ctx.fillStyle = css(
            mix(hex('#123f6c'), hex('#eaf4ff'), lit * amp + (still && w.on ? 0.8 : 0)),
          )
          ctx.fillRect(b.x + 8 + w.col * 16, base - b.h + 12 + w.row * 22, 9, 12)
        }
        if (amp && (hover > 0 ? Math.random() < dt * 6 : Math.random() < dt * 0.35))
          coins.push({ x: b.x + b.w / 2, y: base - b.h, vy: -60, life: 1 })
      }
      for (let i = coins.length - 1; i >= 0; i--) {
        const c = coins[i]!
        c.vy += 220 * dt
        c.y += c.vy * dt
        if (c.y > base - 8) {
          c.y = base - 8
          c.life -= dt * 3
        }
        if (c.life <= 0) {
          coins.splice(i, 1)
          continue
        }
        ctx.save()
        ctx.globalAlpha = c.life
        ctx.shadowColor = '#9fd0ff'
        ctx.shadowBlur = 8
        ctx.fillStyle = '#d6eaff'
        ctx.beginPath()
        ctx.ellipse(c.x, c.y, 7 * Math.abs(Math.cos(clk * 6 + c.x)), 7, 0, 0, TAU)
        ctx.fill()
        ctx.restore()
      }
    },
  }
}
