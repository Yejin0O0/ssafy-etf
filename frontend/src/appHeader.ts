import { HeaderAccount } from '@/features/auth'
import { EtfSearchBox } from '@/features/etf'
import { appHeaderParts } from '@/shared/components/appHeaderParts'

/** 전역 헤더에 넣을 검색창과 계정 영역 (MVP-H03). main.ts·Storybook·Vitest 설정이 함께 쓴다 */
export const appHeader = appHeaderParts({ search: EtfSearchBox, account: HeaderAccount })
