import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia } from 'pinia'
import { ApiError, NetworkError } from '@/shared/api'
import { useAuthStore } from './useAuthStore'
import { refreshAccessToken } from '../api/authApi'
import {
  announceAuthSessionLogout,
  blockAuthSessionRestore,
  onAuthSessionChange,
} from '../api/authSession'

vi.mock('../api/authApi')
vi.mock('../api/authSession')

// 교체 응답 유실 재현 (#99, 인증 설계 03). 서버의 Rotation 판단과 탭들이 함께 쓰는 쿠키를 흉내 낸다.
const GRACE_MS = 10_000

type Loss = 'response' | 'body'

const server = {
  now: 0,
  seq: 1,
  used: new Map<string, number>(),
  familyRevoked: false,
  refresh(sent: string): { accessToken: string; refreshToken: string } {
    if (this.familyRevoked) throw new ApiError(401, 'AUTH_REFRESH_INVALID', [])
    const usedAt = this.used.get(sent)
    if (usedAt !== undefined) {
      if (this.now - usedAt < GRACE_MS) throw new ApiError(401, 'AUTH_REFRESH_RETRY', [])
      this.familyRevoked = true
      throw new ApiError(401, 'AUTH_REFRESH_REUSED', [])
    }
    this.used.set(sent, this.now)
    this.seq++
    return { accessToken: `access-${this.seq}`, refreshToken: `R${this.seq}` }
  },
}
// 브라우저의 HttpOnly 쿠키. 모든 탭이 같은 값을 보낸다
let cookie = 'R1'
let nextLoss: Loss | undefined
const sent: string[] = []

function openTab() {
  return useAuthStore(createPinia())
}

beforeEach(() => {
  vi.resetAllMocks()
  vi.mocked(onAuthSessionChange).mockImplementation(() => vi.fn<() => void>())
  server.now = 0
  server.seq = 1
  server.used.clear()
  server.familyRevoked = false
  cookie = 'R1'
  nextLoss = undefined
  sent.length = 0
  vi.mocked(refreshAccessToken).mockImplementation(async () => {
    sent.push(cookie)
    const tokens = server.refresh(cookie)
    const loss = nextLoss
    nextLoss = undefined
    // 'body': Set-Cookie는 저장됐지만 본문을 못 받았다. 'response': 교체 쿠키도 도착하지 않았다
    if (loss !== 'response') cookie = tokens.refreshToken
    if (loss) throw new NetworkError('timeout')
    return { accessToken: tokens.accessToken }
  })
})

/** 탭 A의 재발급을 서버는 처리했지만 응답이 유실된다 */
async function loseRotationResponse(loss: Loss) {
  nextLoss = loss
  await expect(openTab().refresh()).rejects.toBeInstanceOf(NetworkError)
  expect(server.used.has('R1')).toBe(true)
}

describe('Refresh 교체 응답 유실', () => {
  it('교체 쿠키가 도착하지 않은 직후 다른 탭은 RETRY로 한 번만 더 시도하고, 묶음은 끝내지 않는다', async () => {
    await loseRotationResponse('response')
    const otherTab = openTab()
    otherTab.setAccessToken('still-valid-access')

    server.now = 3_000
    const restoringTab = openTab()
    await restoringTab.restore()

    expect(restoringTab.isLoggedIn).toBe(false)
    // 첫 요청과 RETRY 뒤 한 번의 재시도뿐이다
    expect(sent).toEqual(['R1', 'R1', 'R1'])
    expect(server.familyRevoked).toBe(false)
    // 서버 묶음이 살아 있으니 다른 탭의 Access는 그대로 두고, 다른 탭에 로그아웃을 알리거나 복원을 막지 않는다
    expect(otherTab.accessToken).toBe('still-valid-access')
    expect(announceAuthSessionLogout).not.toHaveBeenCalled()
    expect(blockAuthSessionRestore).not.toHaveBeenCalled()
  })

  it('유예 10초가 지난 뒤 다른 탭이 쓴 Refresh를 보내면 재시도 없이 REUSED로 끝나고 서버가 묶음을 끝낸다', async () => {
    await loseRotationResponse('response')

    server.now = GRACE_MS
    const tab = openTab()
    await expect(tab.refresh()).rejects.toMatchObject({ code: 'AUTH_REFRESH_REUSED' })

    expect(sent).toEqual(['R1', 'R1'])
    expect(server.familyRevoked).toBe(true)
    expect(tab.isLoggedIn).toBe(false)
    // 묶음 종료는 서버가 하고, 다른 탭은 다음 요청의 AUTH_TOKEN_INVALID로 비로그인이 된다
    expect(announceAuthSessionLogout).not.toHaveBeenCalled()
  })

  it('유예 안 RETRY 뒤 유예가 지나 다시 오면 그때 묶음을 끝낸다', async () => {
    await loseRotationResponse('response')

    server.now = 9_000
    await expect(openTab().refresh()).rejects.toMatchObject({ code: 'AUTH_REFRESH_RETRY' })
    expect(server.familyRevoked).toBe(false)

    server.now = GRACE_MS
    await expect(openTab().refresh()).rejects.toMatchObject({ code: 'AUTH_REFRESH_REUSED' })
    expect(server.familyRevoked).toBe(true)
  })

  it('교체 쿠키가 저장됐다면 본문을 잃어도 다음 재발급이 새 쿠키로 복구된다', async () => {
    await loseRotationResponse('body')

    server.now = 60_000
    const tab = openTab()
    await tab.restore()

    expect(tab.isLoggedIn).toBe(true)
    expect(sent).toEqual(['R1', 'R2'])
    expect(server.familyRevoked).toBe(false)
  })

  it('잠금 없이 동시에 보낸 탭은 RETRY 뒤 앞선 응답의 쿠키로 복구된다', async () => {
    const first = openTab()
    const concurrent = openTab()
    // 두 번째 탭이 첫 탭의 쿠키가 오기 전에 R1을 보내 서버가 RETRY를 주는 상황을 호출 순서로 재현한다
    const defaultSend = vi.mocked(refreshAccessToken).getMockImplementation()!
    vi.mocked(refreshAccessToken)
      .mockImplementationOnce(defaultSend)
      .mockImplementationOnce(async () => {
        sent.push('R1')
        server.refresh('R1')
        return { accessToken: 'unreachable' }
      })
    await first.refresh()

    server.now = 200
    await expect(concurrent.refresh()).resolves.toBe('access-3')

    expect(sent).toEqual(['R1', 'R1', 'R2'])
    expect(server.familyRevoked).toBe(false)
  })

  it('요청이 서버에 닿기 전에 끊겼다면 같은 쿠키로 복구된다', async () => {
    vi.mocked(refreshAccessToken).mockRejectedValueOnce(new NetworkError('offline'))
    await expect(openTab().refresh()).rejects.toBeInstanceOf(NetworkError)

    server.now = 60_000
    const tab = openTab()
    await tab.restore()

    expect(tab.isLoggedIn).toBe(true)
    expect(sent).toEqual(['R1'])
  })
})
