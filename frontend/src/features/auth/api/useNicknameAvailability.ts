import { useQuery } from '@tanstack/vue-query'
import { computed, onScopeDispose, ref, watch, type Ref } from 'vue'

import { authKeys } from './authKeys'
import { checkNicknameAvailability } from './authApi'

/** 입력이 멈추고 이만큼 지나면 확인한다 */
export const NICKNAME_CHECK_DELAY_MS = 300

/**
 * 닉네임을 입력하는 동안 사용 가능 여부를 확인한다 (MVP-A01). 비어 있거나 skip이 true면 확인하지 않는다
 * (닉네임 변경에서 내 닉네임의 대소문자만 바꾼 값, MVP-A11)
 */
export function useNicknameAvailability(
  nickname: Ref<string>,
  skip: Ref<boolean> = computed(() => false),
) {
  const settled = ref(nickname.value)
  let timer: ReturnType<typeof setTimeout> | undefined
  watch(nickname, (value) => {
    clearTimeout(timer)
    timer = setTimeout(() => (settled.value = value), NICKNAME_CHECK_DELAY_MS)
  })
  onScopeDispose(() => clearTimeout(timer))

  const query = useQuery({
    queryKey: computed(() => authKeys.nicknameAvailability(settled.value)),
    queryFn: ({ signal }) => checkNicknameAvailability(settled.value, signal),
    enabled: computed(() => settled.value.length > 0 && !skip.value),
    staleTime: 0,
  })
  /** 입력이 멈춘 값의 확인 결과일 때만 쓴다 */
  const isSettled = computed(() => settled.value === nickname.value)
  return { ...query, isSettled }
}
