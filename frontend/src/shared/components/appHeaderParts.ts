import type { App, Component, InjectionKey } from 'vue'

/**
 * 전역 헤더(MVP-H03)의 도메인 부품. 검색창은 etf, 계정 영역은 auth 도메인이 만든다.
 * `shared/`는 `features/`를 import하지 않으므로(FE 컨벤션) 앱을 만들 때 `appHeaderParts`로 넘기고 AppLayout이 꺼내 쓴다.
 */
export interface AppHeaderParts {
  /** 헤더 가운데 검색창. AppLayout이 form[role=search]로 감싼다 */
  search: Component
  /** 헤더 오른쪽 끝 로그인 버튼·닉네임 메뉴 */
  account: Component
}

export const APP_HEADER_PARTS: InjectionKey<AppHeaderParts> = Symbol('appHeaderParts')

/** 앱에 전역 헤더 부품을 넘기는 플러그인. main.ts·Storybook·테스트 설정이 같은 부품을 쓴다 */
export function appHeaderParts(parts: AppHeaderParts) {
  return { install: (app: App) => app.provide(APP_HEADER_PARTS, parts) }
}
