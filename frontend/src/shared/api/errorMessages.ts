import { ApiError, NetworkError } from './errors'

// 오류 코드 → 사용자 메시지 (FE 컨벤션 7절). 서버의 detail이나 코드를 화면에 그대로 띄우지 않는다.
// 기능을 만들며 도메인 오류 코드를 추가한다. 화면마다 문구가 정해진 경우는 기능 명세를 따른다.
export const DEFAULT_ERROR_MESSAGE = '잠시 후 다시 시도해주세요.'

const NETWORK_MESSAGES: Record<NetworkError['kind'], string> = {
  offline: '인터넷 연결을 확인해주세요.',
  timeout: '응답이 늦어지고 있어요. 잠시 후 다시 시도해주세요.',
}

const ERROR_MESSAGES: Record<string, string> = {}

export function getErrorMessage(error: unknown): string {
  if (error instanceof NetworkError) return NETWORK_MESSAGES[error.kind]
  if (error instanceof ApiError) return ERROR_MESSAGES[error.code] ?? DEFAULT_ERROR_MESSAGE
  return DEFAULT_ERROR_MESSAGE
}
