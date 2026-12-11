// 문항 그림. 목업 「ETF 탐색 홈 · 미니멀」의 문항별 그림을 그대로 옮겼다.
// 그림 안의 색은 목업 일러스트 고유 색이라 토큰 클래스가 아닌 SVG 속성으로 둔다. 장식이라 aria-hidden이다
type Point = [number, number]

const ILLUSTRATIONS: Record<number, string> = (() => {
  const N = '#121a4b',
    B = '#dbe3fb',
    B2 = '#a9b8f2',
    O = '#ff7a1a',
    Y = '#f8d77f',
    Y2 = '#fbe7ad',
    Y3 = '#efc35a',
    W = '#fff'
  const spk = (x: number, y: number, c: string, r = 0, d = 0) =>
    `<g class="spk" style="--d:${d}s" transform="translate(${x} ${y}) rotate(${r})" stroke="${c}" stroke-width="4.5" stroke-linecap="round"><path d="M-22 6l-12 -6M-6 -6l-6-16M12 -8l2-18"/></g>`
  const sv = (b: string, l: Point = [40, 40], r: Point = [520, 52]) =>
    `<svg class="ill" viewBox="0 0 560 240" aria-hidden="true" fill="none" stroke="${N}" stroke-width="3.2" stroke-linecap="round" stroke-linejoin="round">${spk(l[0], l[1], '#2433d6', 0, 0.5)}${spk(r[0], r[1], O, 18, 0.65)}${b}</svg>`
  const g = (d: number, s: string) => `<g class="pop" style="--d:${d}s">${s}</g>`
  const check = (x: number, y: number, c = O) =>
    `<path d="M${x - 9} ${y}l6 7 12-14" stroke="${c}" stroke-width="4"/>`
  return {
    1: sv(
      g(0.05, `<rect x="80" y="96" width="300" height="122" rx="16" fill="${W}"/>`) +
        g(
          0.25,
          `<path d="M152 34h196a10 10 0 0 1 10 10v28a10 10 0 0 1-10 10H272l-12 14-12-14H152a10 10 0 0 1-10-10V44a10 10 0 0 1 10-10Z" fill="${W}"/><path d="M172 68l12-22 12 22Z" stroke="${O}" stroke-width="3"/><path d="M184 54v6M184 64v.5" stroke="${O}" stroke-width="3"/><text x="206" y="67" font-size="22" font-weight="700" fill="${N}" stroke="none">배송 지연</text>`,
        ) +
        `<path class="dr" pathLength="1" d="M136 160h88" stroke="${O}" stroke-width="4"/><path class="dr" pathLength="1" d="M236 160h80" stroke="${B2}" stroke-width="4" style="--d:.3s"/>` +
        g(
          0.15,
          `<circle cx="134" cy="160" r="17" fill="${O}" stroke="${O}"/>${check(134, 161, W)}`,
        ) +
        g(
          0.35,
          `<circle cx="228" cy="160" r="17" fill="${O}" stroke="${O}"/>${check(228, 161, W)}`,
        ) +
        g(0.55, `<circle cx="322" cy="160" r="15" fill="${B}" stroke="${B2}"/>`) +
        g(
          0.45,
          `<path d="M410 112l58-22 62 22v74l-62 26-58-26Z" fill="${Y3}"/><path d="M410 112l58 24 62-24" fill="none"/><path d="M410 112l58 24v76l-58-26Z" fill="${Y}"/><path d="M410 112l58-22 62 22-62 24Z" fill="${Y2}"/><path d="M440 100l60 24" stroke="${W}" stroke-width="10"/><path d="M480 168l30-12v-18l-30 12Z" fill="${W}" stroke="none"/><path d="M486 156l18-7M486 162l18-7" stroke="#2f5bd6" stroke-width="2.6"/>`,
        ),
    ),
    2: sv(
      g(
        0.05,
        `<g transform="rotate(-3 186 150)"><rect x="66" y="66" width="240" height="160" rx="14" fill="${W}"/><path d="M66 96h240"/><path d="M110 74v-20a10 10 0 0 1 20 0v20M170 74v-20a10 10 0 0 1 20 0v20M230 74v-20a10 10 0 0 1 20 0v20" fill="none"/><rect x="88" y="116" width="96" height="88" rx="4" fill="${B}" stroke="none"/><path d="M106 162l64-22c8-3 14 4 8 9l-20 14 6 26-8 4-14-22-18 10 2 10-6 3-7-14-12-8 3-5 10 3z" fill="#7d93ea" stroke="none"/></g>`,
      ) +
        [0, 1, 2]
          .map((i) =>
            g(
              0.3 + i * 0.12,
              `<path d="M210 ${130 + i * 24}h44" stroke="${B2}" stroke-width="4"/>${check(278, 130 + i * 24)}`,
            ),
          )
          .join('') +
        g(
          0.25,
          `<path d="M352 150a30 30 0 0 1 8-58a44 44 0 0 1 84-4a34 34 0 0 1 30 62Z" fill="${B}"/>`,
        ) +
        [
          [372, 176],
          [398, 176],
          [424, 176],
          [450, 176],
          [386, 206],
          [412, 206],
        ]
          .map(
            ([x, y], i) =>
              `<path class="drop" style="--d:${i * 0.18}s" d="M${x} ${y}l-6 16" stroke="#2433d6" stroke-width="4"/>`,
          )
          .join(''),
      [40, 44],
      [505, 40],
    ),
    3: sv(
      g(0.05, `<rect x="96" y="70" width="380" height="156" rx="14" fill="${W}"/>`) +
        `<path class="area" d="M130 104L176 128L210 116L248 152L278 136L318 168L350 168L408 196L408 214L130 214Z" fill="${B}" stroke="none"/>` +
        `<path class="dr" pathLength="1" d="M130 104L176 128L210 116L248 152L278 136L318 168L350 168L408 196" stroke="#2433d6" stroke-width="4" style="--d:.25s"/>` +
        g(0.2, `<circle cx="130" cy="104" r="10" fill="${W}"/>`) +
        g(1.05, `<circle cx="408" cy="196" r="11" fill="${O}" stroke="${O}"/>`) +
        g(
          0.3,
          `<path d="M126 36h112a10 10 0 0 1 10 10v26a10 10 0 0 1-10 10h-82l-12 12-10-12h-8a10 10 0 0 1-10-10V46a10 10 0 0 1 10-10Z" fill="${W}"/><text x="182" y="68" text-anchor="middle" font-size="22" font-weight="700" fill="${N}" stroke="none">100만 원</text>`,
        ) +
        g(
          1.15,
          `<path d="M392 128h102a10 10 0 0 1 10 10v26a10 10 0 0 1-10 10h-74l-12 12-10-12h-6a10 10 0 0 1-10-10v-26a10 10 0 0 1 10-10Z" fill="${W}"/><text x="443" y="160" text-anchor="middle" font-size="22" font-weight="700" fill="${N}" stroke="none">80만 원</text>`,
        ),
      [44, 40],
      [530, 90],
    ),
    4: sv(
      g(
        0.08,
        `<ellipse cx="118" cy="92" rx="58" ry="27" fill="${W}"/><ellipse cx="118" cy="92" rx="44" ry="18" stroke="${B}" stroke-width="2"/><ellipse cx="104" cy="86" rx="20" ry="11" fill="#9edc8a" transform="rotate(-20 104 86)"/><ellipse cx="130" cy="84" rx="18" ry="10" fill="#9edc8a" transform="rotate(18 130 84)"/><circle cx="110" cy="92" r="8" fill="${O}"/><circle cx="126" cy="94" r="8" fill="${O}"/><circle cx="118" cy="80" r="7.5" fill="${O}"/>`,
      ) +
        g(
          0.2,
          `<ellipse cx="252" cy="126" rx="58" ry="27" fill="${W}"/><ellipse cx="252" cy="126" rx="44" ry="18" stroke="${B}" stroke-width="2"/>${[226, 272].map((x) => `<rect x="${x - 18}" y="118" width="36" height="16" rx="7" fill="#fff7e6"/><rect x="${x - 19}" y="110" width="38" height="12" rx="6" fill="#ff9a52"/><path d="M${x - 8} 112l-3 8M${x + 2} 112l-3 8M${x + 12} 112l-3 8" stroke="${W}" stroke-width="2"/>`).join('')}`,
        ) +
        g(
          0.32,
          `<ellipse cx="128" cy="186" rx="58" ry="27" fill="${W}"/><ellipse cx="128" cy="186" rx="44" ry="18" stroke="${B}" stroke-width="2"/><path d="M98 194h56v-30Z" fill="#fde8c4"/><path d="M98 194h56v-30Z"/><path d="M110 188h44" stroke="#f29bb0" stroke-width="4"/><circle cx="150" cy="160" r="8" fill="${O}"/><path d="M150 152q2-8 8-9" stroke="#3b8a5a" stroke-width="2.6"/>`,
        ) +
        g(
          0.5,
          `<text x="318" y="148" font-size="34" font-weight="800" font-style="italic" fill="${N}" stroke="none">vs</text>`,
        ) +
        g(
          0.6,
          `<ellipse cx="462" cy="138" rx="86" ry="54" fill="${W}"/><ellipse cx="462" cy="138" rx="70" ry="42" stroke="${B}" stroke-width="2"/><ellipse cx="444" cy="128" rx="40" ry="26" fill="#c98a4b"/><clipPath id="stk"><ellipse cx="444" cy="128" rx="37" ry="23"/></clipPath><g clip-path="url(#stk)"><path d="M414 112l60 44M414 130l40 30M424 100l50 36M414 146l60-44M424 156l50-36M414 128l40-30" stroke="${N}" stroke-width="2.2" opacity=".8"/></g><circle cx="476" cy="160" r="11" fill="#f7cf73"/><circle cx="498" cy="156" r="10" fill="#f7cf73"/><path d="M490 132a9 9 0 0 1 4-16a9 9 0 0 1 16 0a9 9 0 0 1 2 16Z" fill="#9edc8a"/>`,
        ),
      [44, 40],
      [530, 40],
    ),
    5: sv(
      [0, 1, 2]
        .map((i) => {
          const x = 44 + i * 170,
            hi = i === 1
          return g(
            0.1 + i * 0.12,
            `<rect x="${x}" y="70" width="150" height="112" rx="14" fill="${hi ? '#fff1e3' : W}" stroke="${hi ? O : N}" stroke-width="${hi ? 4 : 3.2}"/><path d="M${x + 64} 96v34l30-17Z" fill="${hi ? O : B2}" stroke="none"/><path d="M${x + 20} 152h110M${x + 20} 166h62" stroke="${hi ? '#ffb67a' : B2}" stroke-width="4"/>`,
          )
        })
        .join(''),
      [60, 40],
      [322, 30],
    ),
    6: sv(
      `<circle class="pop" cx="200" cy="138" r="92" stroke="${B2}" stroke-width="4" stroke-dasharray="14 12"/>` +
        g(
          0.1,
          `<rect x="168" y="22" width="64" height="74" rx="6" fill="${W}"/><path d="M184 96V44h32v52"/>${[0, 1].map((r) => [0, 1].map((c) => `<rect x="${190 + c * 12}" y="${52 + r * 14}" width="7" height="7" fill="#2f5bd6" stroke="none"/>`).join('')).join('')}`,
        ) +
        g(
          0.25,
          `<rect x="62" y="160" width="84" height="66" rx="6" fill="${W}"/><path d="M76 212v-30l18 10v-10l18 10v-10l18 10v20Z" fill="${W}"/><path d="M80 184v-14h8v18" fill="${O}"/><path d="M70 212h70"/>${[0, 1, 2].map((c) => `<rect x="${88 + c * 12}" y="200" width="6" height="6" fill="#2f5bd6" stroke="none"/>`).join('')}`,
        ) +
        g(
          0.4,
          `<rect x="254" y="160" width="84" height="66" rx="6" fill="${W}"/><path d="M266 186h60v28h-60Z" fill="${W}"/><path d="M262 186l8-16h52l8 16Z" fill="${O}"/><path d="M276 170l-4 16M296 170v16M314 170l4 16" stroke="${W}" stroke-width="5"/><path d="M262 186l8-16h52l8 16Z"/><rect x="288" y="196" width="16" height="18" fill="${W}"/>`,
        ) +
        g(
          0.7,
          `<path d="M424 214V96h104v118" fill="${W}"/><path d="M410 214h132"/><rect x="438" y="66" width="76" height="44" rx="4" fill="${O}" stroke="${N}"/><path d="M450 98l16-12 10 7 20-16M486 76h12v12" stroke="${W}" stroke-width="4"/>${[0, 1, 2].map((r) => [0, 1, 2].map((c) => `<rect x="${444 + c * 24}" y="${126 + r * 20}" width="10" height="9" fill="#2f5bd6" stroke="none"/>`).join('')).join('')}<path d="M462 214v-24h28v24"/>`,
        ),
      [40, 40],
      [540, 52],
    ),
    7: sv(
      g(
        0.05,
        `<path d="M98 80l-28 136h32Z" fill="${B}"/><path d="M98 80l272-8 12 144-280 2Z" fill="${W}"/>`,
      ) +
        (
          [
            [152, 116, 1],
            [228, 114, 1],
            [302, 112, 0],
            [156, 176, 0],
            [232, 174, 0],
            [306, 172, 0],
          ] as [number, number, number][]
        )
          .map(([x, y, on], i) =>
            on
              ? `<g class="stamp" style="--d:${0.35 + i * 0.25}s"><circle cx="${x}" cy="${y}" r="23" fill="${O}" stroke="${O}"/><path d="M${x - 10} ${y - 7}h17v9a7 7 0 0 1-7 7h-3a7 7 0 0 1-7-7ZM${x + 7} ${y - 4}h3a4 4 0 0 1 0 8h-3" stroke="${W}" stroke-width="3"/></g>`
              : g(
                  0.2 + i * 0.05,
                  `<circle cx="${x}" cy="${y}" r="21" fill="${W}" stroke="${B2}" stroke-width="3"/>`,
                ),
          )
          .join('') +
        g(
          0.6,
          `<path d="M420 114h100l-13 112h-74Z" fill="${W}"/><rect x="410" y="96" width="120" height="20" rx="3" fill="${W}"/><path d="M424 96l8-16h76l8 16Z" fill="${W}"/><path d="M425 142h90l-6 54h-78Z" fill="${Y}"/><path d="M460 160h16v9a6 6 0 0 1-6 6h-4a6 6 0 0 1-6-6ZM476 163h3a3 3 0 0 1 0 6h-3" stroke="${N}" stroke-width="2.6"/>`,
        ),
      [150, 40],
      [530, 40],
    ),
    8: sv(
      g(
        0.05,
        `<rect x="96" y="70" width="210" height="150" rx="16" fill="${W}"/><path d="M96 104h210"/><path d="M136 80v-24a11 11 0 0 1 22 0v24M188 80v-24a11 11 0 0 1 22 0v24M240 80v-24a11 11 0 0 1 22 0v24" fill="none"/>${[0, 1].map((r) => [0, 1, 2, 3].map((c) => `<rect x="${122 + c * 40}" y="${124 + r * 40}" width="26" height="24" rx="3" fill="${B}" stroke="none"/>`).join('')).join('')}`,
      ) +
        g(0.5, check(226, 178)) +
        g(
          0.35,
          `<path d="M352 132v-14a40 40 0 0 1 40-40h92a40 40 0 0 1 40 40v14Z" fill="${Y2}"/><rect x="352" y="132" width="172" height="78" rx="6" fill="${Y}"/><path d="M386 80v130M490 80v130" stroke="${Y3}" stroke-width="10"/><path d="M386 80v130M490 80v130" stroke="${N}" stroke-width="0"/><rect x="416" y="116" width="44" height="42" rx="7" fill="${W}"/><circle cx="438" cy="133" r="5" fill="${N}"/><path d="M438 136v10" stroke-width="4"/>`,
        ),
      [80, 40],
      [510, 60],
    ),
    9: sv(
      `<path class="dr" pathLength="1" d="M168 182h94M346 172h104" stroke-width="3.6" style="--d:.5s"/>` +
        (
          [
            [120, 1, 0.1],
            [300, 2, 0.35],
            [480, 3, 0.6],
          ] as [number, number, number][]
        )
          .map(([x, n, d]) =>
            g(
              d,
              [...Array(n)]
                .map((_, k) => {
                  const y = 196 - k * 26
                  return `<path d="M${x - 50} ${y - 14}v20a50 16 0 0 0 100 0v-20" fill="${Y}"/><ellipse cx="${x}" cy="${y - 14}" rx="50" ry="16" fill="${Y}"/>`
                })
                .join('') +
                `<text x="${x}" y="${196 - (n - 1) * 26 - 8}" text-anchor="middle" font-size="22" font-weight="800" fill="${N}" stroke="none">₩</text>`,
            ),
          )
          .join(''),
      [70, 70],
      [540, 40],
    ),
    10: sv(
      `<path class="dr" pathLength="1" d="M60 150h386" stroke-width="3.6"/><path class="pop" style="--d:.8s" d="M434 138l14 12-14 12"/>` +
        (
          [
            [112, '1년'],
            [296, '3년'],
          ] as [number, string][]
        )
          .map(([x, t], i) =>
            g(
              0.25 + i * 0.2,
              `<circle cx="${x}" cy="150" r="13" fill="${B}"/><path d="M${x - 44} 62h88a10 10 0 0 1 10 10v28a10 10 0 0 1-10 10h-30l-14 14-14-14h-30a10 10 0 0 1-10-10V72a10 10 0 0 1 10-10Z" fill="${W}"/><text x="${x}" y="96" text-anchor="middle" font-size="24" font-weight="700" fill="${N}" stroke="none">${t}</text>`,
            ),
          )
          .join('') +
        g(
          0.75,
          `<path d="M470 128v40a44 16 0 0 0 88 0v-40" fill="${Y3}"/><ellipse cx="514" cy="128" rx="44" ry="16" fill="${Y}"/><path d="M470 148a44 16 0 0 0 88 0" fill="none"/><text x="514" y="135" text-anchor="middle" font-size="22" font-weight="800" fill="${N}" stroke="none">₩</text>`,
        ),
      [60, 40],
      [510, 60],
    ),
    11: sv(
      g(
        0.05,
        `<rect x="64" y="84" width="110" height="110" rx="16" fill="${W}"/><rect x="86" y="106" width="66" height="66" rx="8" fill="${B}"/>${[0, 1, 2, 3].map((i) => `<path d="M${86 + i * 22} 84v-20M${86 + i * 22} 194v20M64 ${106 + i * 22}h-20M174 ${106 + i * 22}h20"/>`).join('')}`,
      ) +
        `<path class="dr" pathLength="1" d="M194 140h28M330 140h28" style="--d:.4s"/>` +
        g(
          0.3,
          `<rect x="222" y="98" width="108" height="86" rx="12" fill="${W}"/><text x="276" y="158" text-anchor="middle" font-size="46" font-weight="800" fill="${N}" stroke="none">AI</text>`,
        ) +
        g(
          0.55,
          `<rect x="358" y="100" width="150" height="80" rx="14" fill="${W}"/><path d="M508 124h12a6 6 0 0 1 6 6v20a6 6 0 0 1-6 6h-12"/>${[0, 1, 2].map((i) => `<rect class="pop" style="--d:${0.8 + i * 0.15}s" x="${374 + i * 42}" y="116" width="32" height="48" rx="5" fill="${O}" stroke="none"/>`).join('')}`,
        ),
      [60, 40],
      [440, 56],
    ),
  }
})()

/** 문항 ID(`q01`~`q11`)의 그림. 없는 ID면 undefined */
export function questionIllustration(questionId: string): string | undefined {
  const match = /^q(\d{2})$/.exec(questionId)
  return match ? ILLUSTRATIONS[Number(match[1])] : undefined
}
