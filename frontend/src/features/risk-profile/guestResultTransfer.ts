import { readonly, shallowRef } from 'vue'
import { useAuthStore } from '@/features/auth'
import { isTransferDeclined, readGuestResult } from './guestResultStorage'

/** 지금 묻고 있는 결과 이전. 저장 선택창(GuestResultTransferDialog)이 읽고 끝낸다 */
export type GuestResultTransferRequest = {
  memberId: string
  resultId: string
  /** 사용자가 고른 처리가 끝나면 부른다. 기다리던 화면이 원래 화면으로 돌아간다 */
  finish: () => void
}

const request = shallowRef<GuestResultTransferRequest | null>(null)
let waiting: Promise<void> | null = null

/**
 * 로그인·가입이 끝난 직후, 원래 화면으로 돌아가기 전에 부른다 (MVP-A03, MVP-T12 보충 1).
 * 탭에 이전할 비회원 결과가 있고 이 계정이 그 결과에 [저장하지 않기]를 고른 적이 없으면 저장 선택창을 띄우고,
 * 사용자가 고른 처리가 끝날 때 끝난다. 물을 게 없으면 바로 끝난다. 저장이 실패해도 로그인은 그대로다.
 */
export function askGuestResultTransfer(): Promise<void> {
  if (waiting) return waiting
  const memberId = useAuthStore().memberId
  const resultId = readGuestResult()?.resultId
  if (!memberId || !resultId || isTransferDeclined(memberId, resultId)) return Promise.resolve()
  waiting = new Promise<void>((resolve) => {
    request.value = {
      memberId,
      resultId,
      finish: () => {
        request.value = null
        waiting = null
        resolve()
      },
    }
  })
  return waiting
}

export function useGuestResultTransferRequest() {
  return readonly(request)
}
