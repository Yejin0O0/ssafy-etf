import { computed, ref, type Ref } from 'vue'

import { ApiError, getErrorMessage } from '@/shared/api'

import { useNicknameAvailability } from '../api/useNicknameAvailability'

export const NICKNAME_RULE_MESSAGE = '2~10자 한글·영문·숫자로 써 주세요'
const ALLOWED_CHARACTERS = /^[가-힣A-Za-z0-9]+$/

/**
 * 이메일·카카오 가입과 닉네임 변경이 함께 쓰는 닉네임 입력 상태 (MVP-A01·A11).
 * current(내 지금 닉네임)를 주면 그 값과 영문 대소문자만 다른 입력은 중복 확인 없이 쓸 수 있다고 본다
 */
export function useNicknameField(nickname: Ref<string>, current?: Ref<string>) {
  /** 가입·변경 요청에서 서버가 돌려준 오류. 입력을 고치면 지운다 */
  const serverError = ref('')
  // 허용 문자(BE NicknameRule과 같다) 안에서만 본다. 켈빈 기호(U+212A)처럼 소문자로 바꾸면 k가 되는 문자를 거른다
  const isOwn = computed(
    () =>
      !!current &&
      ALLOWED_CHARACTERS.test(nickname.value) &&
      nickname.value.toLowerCase() === current.value.toLowerCase(),
  )
  const check = useNicknameAvailability(nickname, isOwn)

  const error = computed(() => {
    if (serverError.value) return serverError.value
    if (isOwn.value) return ''
    if (nickname.value && check.isError.value) return getErrorMessage(check.error.value)
    const result = check.data.value
    if (!nickname.value || !check.isSettled.value || !result || result.available) return ''
    return result.reason === 'DUPLICATED'
      ? getErrorMessage(new ApiError(409, 'MEMBER_NICKNAME_DUPLICATED', []))
      : NICKNAME_RULE_MESSAGE
  })
  const isAvailable = computed(
    () =>
      (isOwn.value && !serverError.value) ||
      (!!nickname.value &&
        check.isSettled.value &&
        check.data.value?.available === true &&
        !serverError.value),
  )

  /** 서버가 거절한 닉네임이 아직 입력에 있을 때만 오류를 붙인다. 그사이 고쳤으면 버린다 */
  function reject(submitted: string, message: string) {
    if (nickname.value === submitted) serverError.value = message
  }

  return { error, isAvailable, serverError, reject }
}
