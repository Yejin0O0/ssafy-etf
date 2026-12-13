import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { VueQueryPlugin } from '@tanstack/vue-query'
import { createPinia, setActivePinia } from 'pinia'

import { useAuthStore } from '@/features/auth'
import { ApiError, configureAuth, createQueryClient, http, NetworkError } from '@/shared/api'
import { useToast } from '@/shared/composables/useToast'
import {
  clearGuestResult,
  clearTransferMarks,
  isTransferDeclined,
  isTransferUncertain,
  markTransferDeclined,
  readGuestResult,
  saveGuestResult,
} from '../guestResultStorage'
import { riskProfileKeys } from '../api/riskProfileKeys'
import { askGuestResultTransfer, useGuestResultTransferRequest } from '../guestResultTransfer'
import type { GuestRiskProfileResult, RiskProfileMemberResult } from '../types'
import GuestResultTransferDialog from './GuestResultTransferDialog.vue'

const RESULT_ID = '00000000-0000-4000-8000-000000000001'
const CLAIM_PATH = '/api/v1/members/me/risk-profile-result/claim'
const MY_RESULT_PATH = '/api/v1/members/me/risk-profile-result'

const guest: GuestRiskProfileResult = {
  resultId: RESULT_ID,
  profileType: 'D-M-I',
  investmentPeriod: '3년+',
  interestTopic: '반도체',
  riskLimit: 1,
  questionVersion: 1,
  axes: [
    { axis: 'SWING', side: 'D', reason: null },
    { axis: 'BASKET', side: 'M', reason: null },
    { axis: 'PAYOUT', side: 'I', reason: null },
  ],
}

const account = (version: number): RiskProfileMemberResult => ({
  profileType: 'S-M-I',
  investmentPeriod: '1년 안',
  interestTopic: '상관없음',
  riskLimit: 4,
  axes: [],
  questionVersion: 1,
  questionVersionChanged: false,
  completedAt: '2026-12-10T09:05:00+09:00',
  version,
})

const noResult = () => new ApiError(404, 'RISK_PROFILE_RESULT_NOT_FOUND', [])

/** 회원 ID(sub)가 든 Access 토큰. 서명은 보지 않는다 */
const tokenFor = (memberId: string) => `h.${btoa(JSON.stringify({ sub: memberId }))}.s`

function login(memberId = '7') {
  useAuthStore().setAccessToken(tokenFor(memberId))
}

/** 계정 결과 조회 응답을 차례로 정한다. 값이면 성공, 오류면 실패 */
function mockAccount(...responses: (RiskProfileMemberResult | Error)[]) {
  const get = vi.spyOn(http, 'get')
  for (const response of responses) {
    if (response instanceof Error) get.mockRejectedValueOnce(response)
    else get.mockResolvedValueOnce({ data: response })
  }
  return get
}

function mockClaim(...responses: (RiskProfileMemberResult | Error)[]) {
  const post = vi.spyOn(http, 'post')
  for (const response of responses) {
    if (response instanceof Error) post.mockRejectedValueOnce(response)
    else post.mockResolvedValueOnce({ data: response })
  }
  return post
}

const queryClient = createQueryClient()

let mounted: { unmount: () => void } | null = null

function mountDialog() {
  mounted = mount(GuestResultTransferDialog, {
    attachTo: document.body,
    global: { plugins: [[VueQueryPlugin, { queryClient }]] },
  })
  return mounted
}

const dialog = () => document.body.querySelector<HTMLElement>('[role="dialog"]')
const button = (label: string) =>
  [...document.body.querySelectorAll<HTMLButtonElement>('[role="dialog"] button')].find(
    (b) => b.textContent?.trim() === label,
  )!
const toasts = () => useToast().toasts.value.map((t) => t.message)

/** 묻기를 시작하고, 끝났는지 볼 수 있게 한다 */
function ask() {
  let done = false
  const finished = askGuestResultTransfer().then(() => {
    done = true
  })
  return { isDone: () => done, finished }
}

beforeEach(() => {
  setActivePinia(createPinia())
  sessionStorage.clear()
  clearGuestResult()
  clearTransferMarks()
  queryClient.clear()
  vi.restoreAllMocks()
})

afterEach(() => {
  configureAuth(null)
  // 고르지 않고 끝난 시험의 물음을 닫는다
  useGuestResultTransferRequest().value?.finish()
  mounted?.unmount()
  mounted = null
  useToast().clear()
  document.body.innerHTML = ''
})

describe('로그인·가입 뒤 비회원 결과 저장 선택 (MVP-T12 보충)', () => {
  it('탭에 비회원 결과가 없으면 묻지 않고 바로 끝난다', async () => {
    login()
    mountDialog()
    const get = vi.spyOn(http, 'get')

    const asked = ask()
    await flushPromises()

    expect(asked.isDone()).toBe(true)
    expect(dialog()).toBeNull()
    expect(get).not.toHaveBeenCalled()
  })

  it('비회원 결과가 있으면 저장할지 묻고, 고르기 전에는 끝나지 않는다', async () => {
    login()
    saveGuestResult(guest)
    mockAccount(noResult())
    mountDialog()

    const asked = ask()
    await flushPromises()

    expect(dialog()?.textContent).toContain('방금 테스트한 결과를 계정에 저장할까요?')
    expect(button('저장')).toBeTruthy()
    expect(button('저장하지 않기')).toBeTruthy()
    expect(asked.isDone()).toBe(false)
  })

  it('계정에 결과가 없으면 대체 안내를 하지 않는다', async () => {
    login()
    saveGuestResult(guest)
    mockAccount(noResult())
    mountDialog()

    ask()
    await flushPromises()

    expect(dialog()?.textContent).not.toContain('대신')
    expect(button('저장').disabled).toBe(false)
  })

  it('계정에 결과가 있으면 고르기 전에 저장하면 계정 결과가 바뀐다고 알린다', async () => {
    login()
    saveGuestResult(guest)
    const get = mockAccount(account(3))
    mountDialog()

    ask()
    await flushPromises()

    expect(get.mock.calls[0]![0]).toBe(MY_RESULT_PATH)
    expect(dialog()?.textContent).toContain(
      '계정에 저장된 결과가 있어요. 저장하면 그 결과 대신 방금 결과로 바뀌어요.',
    )
  })

  it('계정 결과를 확인하지 못하면 다시 시도하라고 안내하고 [저장]을 막는다. 다시 시도해 확인되면 저장할 수 있다', async () => {
    login()
    saveGuestResult(guest)
    mockAccount(new NetworkError('offline'), account(3))
    mountDialog()

    ask()
    await flushPromises()

    expect(dialog()?.textContent).toContain(
      '계정에 저장된 결과를 확인하지 못했어요. 다시 시도해 주세요.',
    )
    expect(button('저장').disabled).toBe(true)

    button('다시 시도').click()
    await flushPromises()

    expect(dialog()?.textContent).toContain('저장하면 그 결과 대신 방금 결과로 바뀌어요.')
    expect(button('저장').disabled).toBe(false)
  })

  describe('[저장]', () => {
    it('resultId와 확인한 계정 결과 버전만 보내고 결과 값은 보내지 않는다', async () => {
      login()
      saveGuestResult(guest)
      mockAccount(account(3))
      const post = mockClaim(account(4))
      mountDialog()
      ask()
      await flushPromises()

      button('저장').click()
      await flushPromises()

      expect(post).toHaveBeenCalledOnce()
      expect(post.mock.calls[0]![0]).toBe(CLAIM_PATH)
      expect(post.mock.calls[0]![1]).toStrictEqual({ resultId: RESULT_ID, expectedVersion: 3 })
    })

    it('계정에 결과가 없었으면 버전을 null로 보낸다', async () => {
      login()
      saveGuestResult(guest)
      mockAccount(noResult())
      const post = mockClaim(account(1))
      mountDialog()
      ask()
      await flushPromises()

      button('저장').click()
      await flushPromises()

      expect(post.mock.calls[0]![1]).toStrictEqual({ resultId: RESULT_ID, expectedVersion: null })
    })

    it.each([
      ['계정이 바뀌면', () => login('8')],
      ['토큰이 사라지면', () => useAuthStore().$patch({ accessToken: null })],
    ])('저장을 누른 뒤 요청 전 %s 전송하지 않고 비회원 결과를 유지한다', async (_, change) => {
      login()
      saveGuestResult(guest)
      mockAccount(noResult())
      const auth = useAuthStore()
      configureAuth({
        getAccessToken: () => auth.accessToken,
        getGeneration: () => auth.generation,
        refresh: vi.fn<() => Promise<string>>(),
        onAuthFailure: vi.fn<() => void>(),
      })
      const adapter = vi
        .fn<() => Promise<never>>()
        .mockRejectedValue(new Error('예상하지 못한 POST'))
      const post = http.post.bind(http)
      const claim = vi.spyOn(http, 'post').mockImplementationOnce((url, body, config) => {
        change()
        return post(url, body, { ...config, adapter })
      })
      mountDialog()
      const asked = ask()
      await flushPromises()

      button('저장').click()
      await flushPromises()

      expect(claim).toHaveBeenCalledOnce()
      expect(adapter).not.toHaveBeenCalled()
      expect(asked.isDone()).toBe(true)
      expect(readGuestResult()).toEqual(guest)
      expect(isTransferDeclined('7', RESULT_ID)).toBe(false)
      // 보내지 않았으니 응답을 못 받은 저장으로 남기지 않는다
      expect(isTransferUncertain('7', RESULT_ID)).toBe(false)
    })

    it.each([
      ['계정이 바뀌면', () => login('8')],
      ['토큰이 사라지면', () => useAuthStore().$patch({ accessToken: null })],
    ])('보낸 뒤 응답 전에 %s 응답을 버려도 응답을 못 받은 저장으로 남긴다', async (_, change) => {
      login()
      saveGuestResult(guest)
      mockAccount(noResult())
      vi.spyOn(http, 'post').mockImplementationOnce(async () => {
        change()
        await flushPromises()
        throw new Error('auth canceled')
      })
      mountDialog()
      const asked = ask()
      await flushPromises()

      button('저장').click()
      await flushPromises()

      expect(asked.isDone()).toBe(true)
      expect(isTransferDeclined('7', RESULT_ID)).toBe(false)
      expect(isTransferUncertain('7', RESULT_ID)).toBe(true)
    })

    it('성공하면 계정 결과를 쓰는 조회를 다시 읽게 하고 탭의 비회원 결과를 지운 뒤 알리고 끝난다', async () => {
      login()
      saveGuestResult(guest)
      mockAccount(account(3))
      mockClaim(account(4))
      const invalidate = vi.spyOn(queryClient, 'invalidateQueries')
      mountDialog()
      const asked = ask()
      await flushPromises()

      button('저장').click()
      await flushPromises()

      expect(invalidate).toHaveBeenCalledWith({ queryKey: riskProfileKeys.all })
      expect(readGuestResult()).toBeNull()
      expect(toasts()).toContain('테스트 결과를 계정에 저장했어요.')
      expect(dialog()).toBeNull()
      expect(asked.isDone()).toBe(true)
    })

    it('고른 뒤 계정 결과가 바뀌었으면(409) 덮어쓰지 않고 바뀐 계정 결과로 다시 묻는다. 다시 [저장]하면 새 버전을 보낸다', async () => {
      login()
      saveGuestResult(guest)
      const get = mockAccount(noResult(), account(5))
      const post = mockClaim(
        new ApiError(409, 'RISK_PROFILE_RESULT_VERSION_CHANGED', []),
        account(6),
      )
      mountDialog()
      const asked = ask()
      await flushPromises()

      button('저장').click()
      await flushPromises()

      expect(get).toHaveBeenCalledTimes(2)
      expect(asked.isDone()).toBe(false)
      expect(readGuestResult()).toEqual(guest)
      expect(dialog()?.textContent).toContain(
        '그사이 계정 결과가 바뀌었어요. 다시 확인하고 골라 주세요.',
      )
      expect(dialog()?.textContent).toContain('저장하면 그 결과 대신 방금 결과로 바뀌어요.')

      button('저장').click()
      await flushPromises()

      expect(post.mock.calls[1]![1]).toStrictEqual({ resultId: RESULT_ID, expectedVersion: 5 })
      expect(asked.isDone()).toBe(true)
    })

    it('통신이 실패하면 결과를 지우지 않고 다시 시도하라고 안내하며, 다시 누르면 같은 resultId로 보낸다', async () => {
      login()
      saveGuestResult(guest)
      mockAccount(noResult())
      const post = mockClaim(new NetworkError('timeout'), account(1))
      mountDialog()
      const asked = ask()
      await flushPromises()

      button('저장').click()
      await flushPromises()

      expect(readGuestResult()).toEqual(guest)
      expect(asked.isDone()).toBe(false)
      expect(dialog()?.textContent).toContain('저장하지 못했어요. 다시 시도해 주세요.')

      button('저장').click()
      await flushPromises()

      expect(post).toHaveBeenCalledTimes(2)
      expect(post.mock.calls[1]![1]).toStrictEqual({ resultId: RESULT_ID, expectedVersion: null })
      expect(asked.isDone()).toBe(true)
    })

    it('서버가 확정 거부하면(410) 저장할 수 없다고 알리고 이전용 resultId만 지운 채 결과는 남기고 끝난다', async () => {
      login()
      saveGuestResult(guest)
      mockAccount(account(3))
      mockClaim(new ApiError(410, 'RISK_PROFILE_GUEST_RESULT_UNAVAILABLE', []))
      mountDialog()
      const asked = ask()
      await flushPromises()

      button('저장').click()
      await flushPromises()

      expect(toasts()).toContain(
        '이 결과는 계정에 저장할 수 없어요. 다시 테스트하면 저장할 수 있어요.',
      )
      expect(readGuestResult()).toEqual({ ...guest, resultId: null })
      expect(asked.isDone()).toBe(true)
    })

    it('보관한 resultId 형식이 틀려 거절되면(400) 확정 거부처럼 resultId만 지우고 끝난다', async () => {
      login()
      saveGuestResult(guest)
      mockAccount(noResult())
      mockClaim(new ApiError(400, 'INVALID_INPUT', []))
      mountDialog()
      const asked = ask()
      await flushPromises()

      button('저장').click()
      await flushPromises()

      expect(toasts()).toContain(
        '이 결과는 계정에 저장할 수 없어요. 다시 테스트하면 저장할 수 있어요.',
      )
      expect(readGuestResult()).toEqual({ ...guest, resultId: null })
      expect(asked.isDone()).toBe(true)
    })

    it.each([
      ['통신 실패', new NetworkError('offline')],
      ['서버 오류', new ApiError(500, 'INTERNAL_ERROR', [])],
      ['확정 거부', new ApiError(410, 'RISK_PROFILE_GUEST_RESULT_UNAVAILABLE', [])],
    ])('%s로 저장하지 못해도 로그인 상태는 그대로다', async (_, error) => {
      login()
      saveGuestResult(guest)
      mockAccount(noResult())
      mockClaim(error)
      mountDialog()
      ask()
      await flushPromises()

      button('저장').click()
      await flushPromises()

      expect(useAuthStore().isLoggedIn).toBe(true)
    })

    it('이전용 resultId가 지워진 결과는 묻지 않는다', async () => {
      login()
      saveGuestResult({ ...guest, resultId: null })
      mountDialog()

      const asked = ask()
      await flushPromises()

      expect(asked.isDone()).toBe(true)
      expect(dialog()).toBeNull()
    })
  })

  it.each([
    ['다른 계정으로 바뀌면', () => login('8')],
    ['로그아웃되면', () => useAuthStore().$patch({ accessToken: null })],
  ])('묻는 동안 %s 묻기를 끝내고 이전도, 저장하지 않기 기록도 하지 않는다', async (_, change) => {
    login()
    saveGuestResult(guest)
    mockAccount(noResult())
    const post = vi.spyOn(http, 'post')
    mountDialog()
    const asked = ask()
    await flushPromises()

    change()
    await flushPromises()

    expect(asked.isDone()).toBe(true)
    expect(dialog()).toBeNull()
    expect(post).not.toHaveBeenCalled()
    expect(isTransferDeclined('7', RESULT_ID)).toBe(false)
    expect(readGuestResult()).toEqual(guest)
  })

  describe('[저장하지 않기]', () => {
    it('이전을 요청하지 않고 토스트로 알리며 탭의 결과를 남기고 끝난다', async () => {
      login()
      saveGuestResult(guest)
      mockAccount(account(3))
      const post = vi.spyOn(http, 'post')
      mountDialog()
      const asked = ask()
      await flushPromises()

      button('저장하지 않기').click()
      await flushPromises()

      expect(post).not.toHaveBeenCalled()
      expect(toasts()).toContain('계정에 저장하지 않았어요. 이 탭을 닫으면 결과가 사라져요.')
      expect(readGuestResult()).toEqual(guest)
      expect(asked.isDone()).toBe(true)
    })

    it('저장 응답을 받지 못한 뒤 [저장하지 않기]를 누르면 저장하지 않았다고 단정하지 않고, 다음에 다시 묻는다', async () => {
      login()
      saveGuestResult(guest)
      mockAccount(noResult())
      const post = mockClaim(new NetworkError('timeout'))
      mountDialog()
      const asked = ask()
      await flushPromises()
      button('저장').click()
      await flushPromises()

      button('저장하지 않기').click()
      await flushPromises()

      expect(post).toHaveBeenCalledOnce()
      expect(toasts()).not.toContain('계정에 저장하지 않았어요. 이 탭을 닫으면 결과가 사라져요.')
      expect(toasts()).toContain(
        '계정에 저장됐는지 확인하지 못했어요. 이 탭에서 다시 로그인하면 다시 확인할 수 있어요.',
      )
      expect(isTransferDeclined('7', RESULT_ID)).toBe(false)
      expect(readGuestResult()).toEqual(guest)
      expect(asked.isDone()).toBe(true)
    })

    it('응답을 받지 못하고 닫은 결과를 다시 물을 때도 저장 확인 전까지는 저장하지 않았다고 단정하지 않는다', async () => {
      login()
      saveGuestResult(guest)
      mockAccount(noResult(), noResult())
      mockClaim(new NetworkError('timeout'))
      mountDialog()
      ask()
      await flushPromises()
      button('저장').click()
      await flushPromises()
      button('저장하지 않기').click()
      await flushPromises()

      const again = ask()
      await flushPromises()
      button('저장하지 않기').click()
      await flushPromises()

      expect(again.isDone()).toBe(true)
      expect(toasts()).not.toContain('계정에 저장하지 않았어요. 이 탭을 닫으면 결과가 사라져요.')
      expect(isTransferDeclined('7', RESULT_ID)).toBe(false)
    })

    it('응답을 받지 못한 뒤 다시 [저장]해 성공하면 불확실 상태를 지운다', async () => {
      login()
      saveGuestResult({ ...guest })
      mockAccount(noResult(), noResult())
      mockClaim(new NetworkError('timeout'), account(1))
      mountDialog()
      ask()
      await flushPromises()
      button('저장').click()
      await flushPromises()
      button('저장하지 않기').click()
      await flushPromises()

      ask()
      await flushPromises()
      button('저장').click()
      await flushPromises()

      expect(isTransferUncertain('7', RESULT_ID)).toBe(false)
      expect(readGuestResult()).toBeNull()
    })

    it('같은 계정·같은 결과는 그 탭에서 다시 묻지 않는다', async () => {
      login()
      saveGuestResult(guest)
      mockAccount(account(3))
      mountDialog()
      ask()
      await flushPromises()
      button('저장하지 않기').click()
      await flushPromises()

      const again = ask()
      await flushPromises()

      expect(isTransferDeclined('7', RESULT_ID)).toBe(true)
      expect(again.isDone()).toBe(true)
      expect(dialog()).toBeNull()
    })

    it('다른 계정으로 로그인하면 같은 결과라도 다시 묻는다', async () => {
      markTransferDeclined('7', RESULT_ID)
      login('8')
      saveGuestResult(guest)
      mockAccount(noResult())
      mountDialog()

      const asked = ask()
      await flushPromises()

      expect(asked.isDone()).toBe(false)
      expect(dialog()).not.toBeNull()
    })

    it('창을 Esc로 닫으면 저장하지 않기로 본다', async () => {
      login()
      saveGuestResult(guest)
      mockAccount(noResult())
      const post = vi.spyOn(http, 'post')
      mountDialog()
      const asked = ask()
      await flushPromises()

      dialog()!.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
      await flushPromises()

      expect(post).not.toHaveBeenCalled()
      expect(isTransferDeclined('7', RESULT_ID)).toBe(true)
      expect(asked.isDone()).toBe(true)
    })
  })
})
