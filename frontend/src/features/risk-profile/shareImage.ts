import { findProfileTypeContent } from './profileTypeContent'

// 결과 이미지 공유 (MVP-T07). 유형별 세로형 이미지를 미리 만든 파일 대신 화면에서 캔버스로 그린다.
// 그릴 내용과 자리(shareImageLayout)는 순수 함수로 두고, 캔버스에 옮기는 일(renderShareImage)만 브라우저에 맡긴다
export const SHARE_IMAGE_WIDTH = 1080
export const SHARE_IMAGE_HEIGHT = 1920

// 색은 디자인 토큰(theme.css)의 값이다. 캔버스는 CSS 변수를 읽지 못해 값을 그대로 쓴다
const COLOR = {
  page: '#f5f8ff', // --color-page
  ink: '#0e1638', // --color-ink
  inkBody: '#26305c', // --color-ink-body
  inkSub: '#4b5a95', // --color-ink-sub
  brand: '#2433d6', // --color-brand
}
const FONT = "'Pretendard Variable', Pretendard, -apple-system, 'Apple SD Gothic Neo', sans-serif"
const SIDE = 96
const TEXT_WIDTH = SHARE_IMAGE_WIDTH - SIDE * 2
const CENTER = SHARE_IMAGE_WIDTH / 2

export type ShareImageStep =
  | { kind: 'image'; src: string; x: number; y: number; width: number; height: number }
  | {
      kind: 'text'
      text: string
      x: number
      y: number
      font: string
      color: string
      maxWidth: number
    }

/** 유형 코드로 이미지에 그릴 것을 위에서 아래 순서로 돌려준다. 모르는 코드면 null */
export function shareImageLayout(
  profileType: string,
  serviceHost: string,
): ShareImageStep[] | null {
  const content = findProfileTypeContent(profileType)
  if (!content) return null
  const text = (value: string, y: number, font: string, color: string): ShareImageStep => ({
    kind: 'text',
    text: value,
    x: CENTER,
    y,
    font: `${font} ${FONT}`,
    color,
    maxWidth: TEXT_WIDTH,
  })
  const steps: ShareImageStep[] = [
    text('내 투자 스타일', 420, '600 44px', COLOR.inkSub),
    // 원본 비율을 유지해 그릴 영역이다
    { kind: 'image', src: content.image, x: SIDE, y: 500, width: TEXT_WIDTH, height: 592 },
    text(content.name, 1250, '800 96px', COLOR.ink),
  ]
  if (content.tagline) steps.push(text(content.tagline, 1370, '500 52px', COLOR.inkBody))
  steps.push(text(serviceHost, 1780, '700 44px', COLOR.brand))
  return steps
}

/** 저장할 때 쓰는 파일 이름 (예: `S-M-I.png`) */
export function shareImageFileName(profileType: string): string {
  return `${profileType}.png`
}

function loadImage(src: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const image = new Image()
    image.onload = () => resolve(image)
    image.onerror = () => reject(new Error(`이미지를 불러오지 못했어요: ${src}`))
    image.src = src
  })
}

// 한 줄에 넘치면 띄어쓰기 단위로 줄을 바꾼다. 줄 간격은 글자 크기의 1.3배다
function drawWrappedText(
  context: CanvasRenderingContext2D,
  step: ShareImageStep & { kind: 'text' },
) {
  context.font = step.font
  context.fillStyle = step.color
  context.textAlign = 'center'
  context.textBaseline = 'alphabetic'
  const lineHeight = Number(/(\d+)px/.exec(step.font)?.[1] ?? 40) * 1.3
  const lines: string[] = []
  for (const word of step.text.split(' ')) {
    const last = lines.at(-1)
    if (last !== undefined && context.measureText(`${last} ${word}`).width <= step.maxWidth) {
      lines[lines.length - 1] = `${last} ${word}`
    } else {
      lines.push(word)
    }
  }
  lines.forEach((line, i) => context.fillText(line, step.x, step.y + i * lineHeight, step.maxWidth))
}

/** 유형 이미지를 PNG로 그린다. 브라우저 캔버스가 필요하다 */
export async function renderShareImage(profileType: string, serviceHost: string): Promise<Blob> {
  const steps = shareImageLayout(profileType, serviceHost)
  if (!steps) throw new Error(`모르는 유형 코드예요: ${profileType}`)
  const canvas = document.createElement('canvas')
  canvas.width = SHARE_IMAGE_WIDTH
  canvas.height = SHARE_IMAGE_HEIGHT
  const context = canvas.getContext('2d')
  if (!context) throw new Error('캔버스를 쓸 수 없어요')
  await document.fonts?.ready
  context.fillStyle = COLOR.page
  context.fillRect(0, 0, SHARE_IMAGE_WIDTH, SHARE_IMAGE_HEIGHT)
  for (const step of steps) {
    if (step.kind === 'image') {
      const image = await loadImage(step.src)
      const scale = Math.min(step.width / image.naturalWidth, step.height / image.naturalHeight)
      const width = image.naturalWidth * scale
      const height = image.naturalHeight * scale
      const x = step.x + (step.width - width) / 2
      const y = step.y + (step.height - height) / 2
      context.drawImage(image, x, y, width, height)
    } else {
      drawWrappedText(context, step)
    }
  }
  return new Promise((resolve, reject) =>
    canvas.toBlob(
      (blob) => (blob ? resolve(blob) : reject(new Error('이미지를 만들지 못했어요'))),
      'image/png',
    ),
  )
}
