import { describe, expect, it } from 'vitest'

// 모든 화면 상단에 같은 전역 헤더가 나온다 (MVP-H03). 화면 파일의 소스로 확인한다
const pages = import.meta.glob<string>('./*.vue', { query: '?raw', import: 'default', eager: true })
const editor = import.meta.glob<string>('../features/community/components/PostEditEditor.vue', {
  query: '?raw',
  import: 'default',
  eager: true,
})
const sources = { ...pages, ...editor }

/** AppLayout을 직접 쓰지 않는 화면과 그 이유 */
const OWN_HEADER = {
  // 글 수정 화면은 PostEditEditor가 AppLayout을 그린다
  './PostEditPage.vue': 'PostEditEditor',
} as const

describe('전역 헤더를 쓰는 화면 (MVP-H03)', () => {
  it.each(Object.keys(pages).filter((path) => !(path in OWN_HEADER)))(
    '%s는 AppLayout으로 전역 헤더를 그린다',
    (path) => {
      expect(pages[path]).toContain('<AppLayout')
    },
  )

  it.each(Object.entries(OWN_HEADER))('%s는 예외로 %s를 쓴다', (path, component) => {
    expect(pages[path]).toContain(`<${component}`)
  })

  // MVP-H03 예외: 투자 스타일 테스트 문항 화면만 몰입을 위해 자체 헤더(RiskProfileQuestionScreen)를 쓴다
  it('자체 헤더는 테스트 화면의 문항 진행에만 쓴다', () => {
    const users = Object.keys(pages).filter((path) =>
      pages[path]!.includes('<RiskProfileQuestionScreen'),
    )
    expect(users).toEqual(['./RiskProfileTestPage.vue'])
  })

  it.each(Object.keys(sources))('%s는 헤더 메뉴·검색을 화면마다 넘기지 않는다', (path) => {
    expect(sources[path]).not.toMatch(/<AppLayout[^>]*:nav=/)
    expect(sources[path]).not.toContain('#search')
  })
})
