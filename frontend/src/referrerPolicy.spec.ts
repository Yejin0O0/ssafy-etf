import { describe, expect, it } from 'vitest'

import indexHtml from '../index.html?raw'

// 비밀번호 재설정 링크(/password/reset?token=…)처럼 주소에 비밀 값이 있는 화면에서도
// API 요청(로그인 복원, 헤더 검색·내 정보 조회)의 Referer에 경로·쿼리가 실리지 않게 한다.
// API는 같은 출처(Vite 프록시·Nginx)라 브라우저 기본값(strict-origin-when-cross-origin)이면 전체 주소가 간다.
describe('Referrer-Policy (index.html)', () => {
  it('모든 요청의 Referer를 출처까지만 보낸다', () => {
    const meta = new DOMParser()
      .parseFromString(indexHtml, 'text/html')
      .querySelector('meta[name="referrer"]')
    expect(meta?.getAttribute('content')).toBe('strict-origin')
  })

  it('앱 스크립트보다 먼저 선언해 첫 요청부터 적용한다', () => {
    expect(indexHtml.indexOf('name="referrer"')).toBeGreaterThan(-1)
    expect(indexHtml.indexOf('name="referrer"')).toBeLessThan(
      indexHtml.indexOf('src="/src/main.ts"'),
    )
  })
})
