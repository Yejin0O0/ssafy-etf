import { ApiError, NetworkError } from './errors'

// 오류 코드 → 사용자 메시지 (FE 컨벤션 7절). 서버의 detail이나 코드를 화면에 그대로 띄우지 않는다.
// 기능을 만들며 도메인 오류 코드를 추가한다. 화면마다 문구가 정해진 경우는 기능 명세를 따른다.
export const DEFAULT_ERROR_MESSAGE = '잠시 후 다시 시도해주세요.'

const NETWORK_MESSAGES: Record<NetworkError['kind'], string> = {
  offline: '인터넷 연결을 확인해주세요.',
  timeout: '응답이 늦어지고 있어요. 잠시 후 다시 시도해주세요.',
}

const ERROR_MESSAGES: Record<string, string> = {
  // 회원 (MVP-A01). 가입 화면은 '로그인하기' 링크를 함께 보여준다
  MEMBER_EMAIL_DUPLICATED: '이미 가입한 이메일이에요',
  MEMBER_NICKNAME_DUPLICATED: '이미 쓰는 닉네임이에요.',
  MEMBER_KAKAO_ACCOUNT_DUPLICATED: '이미 가입한 카카오 계정이에요. 다시 로그인해 주세요.',
  // 내 정보(MVP-A05) 기준. 회원 페이지·팔로우는 아래 memberPage 문맥 문구를 쓴다
  MEMBER_NOT_FOUND: '회원 정보를 찾을 수 없어요. 다시 로그인해 주세요.',
  // 팔로우 (MVP-C18). 내 회원 페이지는 팔로우 버튼을 숨겨 화면에서는 나오지 않는다
  FOLLOW_SELF_NOT_ALLOWED: '자기 자신은 팔로우할 수 없어요',
  // 회원 탈퇴 (MVP-A06). 탈퇴 확인창이 비밀번호 입력 아래에 보여준다
  MEMBER_WITHDRAWAL_PASSWORD_MISMATCH: '비밀번호를 확인해 주세요.',
  // 로그인 실패와 합쳐 5번 연속 틀려 10분 잠김. 맞는 비밀번호도 거절된다
  MEMBER_WITHDRAWAL_LOCKED: '비밀번호를 여러 번 틀렸어요. 10분 뒤 다시 시도해 주세요',
  // 이메일 탈퇴 API를 카카오 계정이 부른 경우. 화면은 카카오 계정에 탈퇴 버튼을 숨긴다
  // 이메일 인증 (MVP-A01). 틀린 코드는 가입 화면이 ApiError.remainingAttempts로 남은 횟수를 덧붙인다.
  // 1분 안에 다시 보낸 TOO_MANY_REQUESTS는 retryAfterSeconds로 남은 시간을 보여준다
  AUTH_VERIFICATION_CODE_MISMATCH: '코드가 맞지 않아요',
  AUTH_VERIFICATION_CODE_EXPIRED: '코드를 다시 받아 주세요',
  AUTH_VERIFICATION_PROOF_EXPIRED: '이메일 인증을 다시 해 주세요',
  // 비밀번호 찾기 (MVP-A04). 만료·사용됨·무효를 구분하지 않고, 재설정 화면이 비밀번호 찾기 버튼을 함께 보여준다
  AUTH_PASSWORD_RESET_EXPIRED: '링크가 만료됐어요. 다시 요청해 주세요',
  // 이메일 로그인 (MVP-A02). 로그인 화면이 입력 아래에 보여준다. 가입 여부를 드러내지 않게 실패 문구는 하나다
  AUTH_LOGIN_FAILED: '이메일 또는 비밀번호가 맞지 않아요',
  AUTH_LOGIN_LOCKED: '로그인 시도가 많아요. 10분 뒤 다시 시도해 주세요',
  // 카카오 로그인·가입 (MVP-A01·A02). AUTH_OAUTH_FAILED는 로그인 화면 주소의 쿼리로 온다
  AUTH_OAUTH_FAILED: '카카오 로그인을 완료하지 못했어요. 다시 시도해 주세요',
  AUTH_KAKAO_UNSUPPORTED_BROWSER:
    '이 브라우저에서는 카카오 로그인을 지원하지 않아요. 최신 Chrome이나 Edge를 이용해 주세요.',
  AUTH_KAKAO_SIGNUP_EXPIRED: '카카오 로그인부터 다시 해 주세요',
  // 로그인 토큰 (API 규약 9절). 재발급 흐름이 먼저 처리하고, 화면에는 다시 로그인 안내만 남는다
  AUTH_TOKEN_INVALID: '로그인이 끝났어요. 다시 로그인해 주세요.',
  AUTH_REFRESH_INVALID: '로그인이 끝났어요. 다시 로그인해 주세요.',
  // 저장소가 한 번 더 재발급한 뒤에도 실패한 경우에만 화면으로 전달된다
  AUTH_REFRESH_RETRY: '로그인이 끝났어요. 다시 로그인해 주세요.',
  AUTH_REFRESH_REUSED: '보안을 위해 로그아웃했어요. 다시 로그인해 주세요.',
  // ETF (MVP-D01, MVP-W01)
  ETF_NOT_FOUND: '찾을 수 없는 ETF예요',
  // 상장폐지 ETF에는 평가를 남기거나 취소할 수 없다 (MVP-D08). 화면은 이 ETF의 평가 영역을 숨기므로 늦게 상장폐지된 경우에만 나온다
  ETF_DELISTED: '상장폐지된 ETF는 평가할 수 없어요',
  // ETF 목록 다음 페이지의 기준일이 바뀜 (MVP-L02, ADR 0013 보완). 여기는 본문만 둔다.
  // '새로 보기' 버튼은 목록 화면이 이 문구 옆에 함께 띄우고, 보이는 목록은 그대로 둔다
  ETF_LIST_BASE_DATE_CHANGED: '새 종가가 나왔어요',
  // 자연어 검색의 해석이나 임베딩 인덱스가 바뀜 (MVP-L10, ADR 0036). 여기는 본문만 둔다.
  // '새로 보기' 버튼은 목록 화면이 함께 띄우고, 보이는 목록은 그대로 둔다
  ETF_SEARCH_INTERPRETATION_CHANGED: '검색 결과가 바뀌었어요',
  // 관심 ETF (MVP-W01)
  INTEREST_ETF_LIMIT_EXCEEDED: '관심 ETF는 30개까지 담을 수 있어요',
  // 투자 스타일 테스트 제출 (MVP-T04 보충). 화면은 [다시 하기]를 함께 보여준다
  RISK_PROFILE_QUESTION_VERSION_CHANGED: '문항이 바뀌었어요. 처음부터 다시 해 주세요',
  RISK_PROFILE_ATTEMPT_CONFLICT: '결과를 불러오지 못했어요. 처음부터 다시 해 주세요',
  RISK_PROFILE_ATTEMPT_EXPIRED:
    '결과를 다시 불러올 수 있는 시간이 지났어요. 처음부터 다시 해 주세요',
  // 계정에 저장된 테스트 결과가 없음 (MVP-T06·T12). 화면은 오류 안내 대신 '테스트 결과 없음'으로 다룬다
  RISK_PROFILE_RESULT_NOT_FOUND: '저장된 투자 스타일 테스트 결과가 없어요',
  // 결과 이전 (MVP-T12 보충). 저장 선택창은 이 두 코드를 따로 안내한다
  RISK_PROFILE_RESULT_VERSION_CHANGED: '그사이 계정 결과가 바뀌었어요. 다시 확인하고 골라 주세요.',
  RISK_PROFILE_GUEST_RESULT_UNAVAILABLE:
    '이 결과는 계정에 저장할 수 없어요. 다시 테스트하면 저장할 수 있어요.',
  // 커뮤니티 (MVP-C02). 삭제된 글에 댓글 쓰기·수정·삭제 시에도 같은 코드가 나온다
  POST_NOT_FOUND: '찾을 수 없는 글이에요',
  // 댓글 수정·삭제 (MVP-C08·C09). 화면은 안내 뒤 댓글 목록을 다시 불러오고 글에 남는다
  COMMENT_NOT_FOUND: '찾을 수 없는 댓글이에요',
  // ETF 소식 상세 (UPD-05). 없는 ID·숨김·해설 대기를 구분하지 않는다. 화면은 [ETF 소식으로] 버튼을 함께 보인다
  UPDATE_NOT_FOUND: '찾을 수 없는 소식이에요',
}

// 같은 코드라도 화면에 따라 기능 명세의 문구가 다른 경우. 여기에 없는 코드는 위 공통 표를 쓴다
export type ErrorMessageContext = 'memberPage'

const CONTEXT_MESSAGES: Record<ErrorMessageContext, Record<string, string>> = {
  // 회원 페이지·팔로워·팔로잉 목록·팔로우 (MVP-C17~C19). 대상 회원이 없거나 탈퇴함
  memberPage: {
    MEMBER_NOT_FOUND: '찾을 수 없는 회원이에요',
  },
}

export function getErrorMessage(error: unknown, context?: ErrorMessageContext): string {
  if (error instanceof NetworkError) return NETWORK_MESSAGES[error.kind]
  if (error instanceof ApiError) {
    const contextMessage = context ? CONTEXT_MESSAGES[context][error.code] : undefined
    return contextMessage ?? ERROR_MESSAGES[error.code] ?? DEFAULT_ERROR_MESSAGE
  }
  return DEFAULT_ERROR_MESSAGE
}
